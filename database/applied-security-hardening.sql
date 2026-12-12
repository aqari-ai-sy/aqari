-- Aqari AI database security hardening.
-- Applied to the linked Supabase project on 2026-12-12.
-- The Render API must use withAppDb()/withUserDb() transactions so requests SET LOCAL ROLE aqari_app
-- and set transaction-local aqari.user_phone before querying user-owned rows.

BEGIN;

REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA public FROM anon, authenticated, service_role, PUBLIC;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public FROM anon, authenticated, service_role, PUBLIC;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM anon, authenticated, service_role, PUBLIC;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM anon, authenticated, service_role, PUBLIC;

ALTER TABLE public.users ADD COLUMN IF NOT EXISTS session_version integer NOT NULL DEFAULT 0;
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.otp_codes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.agencies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.site_ads ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'aqari_app') THEN
    CREATE ROLE aqari_app NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS;
  END IF;
END
$$;

GRANT aqari_app TO postgres;
GRANT USAGE ON SCHEMA public TO aqari_app;
GRANT SELECT (phone, name, avatar_path, password_hash, session_version) ON public.users TO aqari_app;
GRANT UPDATE (avatar_path, name) ON public.users TO aqari_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.chat_sessions TO aqari_app;
GRANT SELECT (id, name, region, description, logo_url, is_verified, phone, is_featured) ON public.agencies TO aqari_app;

DROP POLICY IF EXISTS users_app_select_own ON public.users;
CREATE POLICY users_app_select_own ON public.users
  FOR SELECT TO aqari_app
  USING (phone = NULLIF(current_setting('aqari.user_phone', true), ''));

DROP POLICY IF EXISTS users_app_update_own ON public.users;
CREATE POLICY users_app_update_own ON public.users
  FOR UPDATE TO aqari_app
  USING (phone = NULLIF(current_setting('aqari.user_phone', true), ''))
  WITH CHECK (phone = NULLIF(current_setting('aqari.user_phone', true), ''));

DROP POLICY IF EXISTS chats_app_select_own ON public.chat_sessions;
CREATE POLICY chats_app_select_own ON public.chat_sessions
  FOR SELECT TO aqari_app
  USING (user_phone = NULLIF(current_setting('aqari.user_phone', true), ''));

DROP POLICY IF EXISTS chats_app_insert_own ON public.chat_sessions;
CREATE POLICY chats_app_insert_own ON public.chat_sessions
  FOR INSERT TO aqari_app
  WITH CHECK (user_phone = NULLIF(current_setting('aqari.user_phone', true), ''));

DROP POLICY IF EXISTS chats_app_update_own ON public.chat_sessions;
CREATE POLICY chats_app_update_own ON public.chat_sessions
  FOR UPDATE TO aqari_app
  USING (user_phone = NULLIF(current_setting('aqari.user_phone', true), ''))
  WITH CHECK (user_phone = NULLIF(current_setting('aqari.user_phone', true), ''));

DROP POLICY IF EXISTS chats_app_delete_own ON public.chat_sessions;
CREATE POLICY chats_app_delete_own ON public.chat_sessions
  FOR DELETE TO aqari_app
  USING (user_phone = NULLIF(current_setting('aqari.user_phone', true), ''));

DROP POLICY IF EXISTS agencies_public_verified_read ON public.agencies;
CREATE POLICY agencies_public_verified_read ON public.agencies
  FOR SELECT TO aqari_app
  USING (is_verified IS TRUE);

DROP POLICY IF EXISTS otp_codes_deny_all ON public.otp_codes;
CREATE POLICY otp_codes_deny_all ON public.otp_codes
  FOR ALL TO anon, authenticated, aqari_app
  USING (false) WITH CHECK (false);

DROP POLICY IF EXISTS site_ads_deny_all ON public.site_ads;
CREATE POLICY site_ads_deny_all ON public.site_ads
  FOR ALL TO anon, authenticated, aqari_app
  USING (false) WITH CHECK (false);


-- Keep OTP verification IDs bound to the exact recipient entered at send time.
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC, anon, authenticated, service_role;
CREATE TABLE IF NOT EXISTS private.otp_verifications (
  verification_id text PRIMARY KEY,
  phone text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  consumed_at timestamptz
);
REVOKE ALL ON TABLE private.otp_verifications FROM PUBLIC, anon, authenticated, service_role;
GRANT USAGE ON SCHEMA private TO postgres;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE private.otp_verifications TO postgres;

-- Run this only after the Render backend with signed-avatar URL support is deployed:
-- UPDATE storage.buckets SET public = false WHERE id = 'aqari-avatars';

COMMIT;
