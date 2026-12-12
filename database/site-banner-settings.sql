-- Applied to Supabase project sklwncmrgdxjvfwvewdp.
-- Private, singleton configuration for the public homepage announcement ticker.
create table if not exists private.site_banner_settings (
  id smallint primary key default 1 check (id = 1),
  message text not null default '🎅🎄 Happy New Year 🎅🎄' check (char_length(message) <= 240),
  enabled boolean not null default true,
  speed_seconds integer not null default 20 check (speed_seconds between 5 and 120),
  background_color text not null default '#251b11' check (background_color ~ '^#[0-9A-Fa-f]{6}$'),
  text_color text not null default '#f4d99e' check (text_color ~ '^#[0-9A-Fa-f]{6}$'),
  updated_at timestamptz not null default now()
);
alter table private.site_banner_settings enable row level security;
revoke all on table private.site_banner_settings from public, anon, authenticated, service_role;
insert into private.site_banner_settings (id) values (1) on conflict (id) do nothing;
