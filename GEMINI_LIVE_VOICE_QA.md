# Gemini Live voice rebuild

This branch adds a new speech-to-speech implementation. It does not deploy to production by itself.

## Architecture

- Browser and native Android clients capture mono PCM16 audio at 16 kHz.
- Gemini Live returns mono PCM16 audio at 24 kHz.
- The preferred transport is a short-lived, single-use Gemini ephemeral token issued by the Render backend. The API key never reaches the browser or Android app.
- If the client cannot open a direct Gemini WebSocket, it falls back to the Render WebSocket relay. The relay uses the server-side GEMINI_LIVE_API_KEY.
- The model order is gemini-3.8-live first, then gemini-live-2.5-flash-native-audio. These are the currently documented conversational Live model IDs used by this branch.
- Silent turns are detected from input transcription and missing real PCM output. The client asks Gemini once to repeat, then moves to the next model.
- Session resumption is attempted when Gemini sends a goAway notice and a resumption handle is available.
- There is intentionally no browser speech-synthesis fallback. All audible assistant speech must come from Gemini.

## Server configuration

The Render web service must have GEMINI_LIVE_API_KEY set to a valid Gemini Developer API key with Live API access. The existing GEMINI_API_KEY is used only as a fallback if the Live-specific variable is absent.

The Node service needs Node.js 22 or later. The build command is npm install; the start command is node index.js.

## Validation already automated

The GitHub Actions workflow:
- installs Node dependencies;
- syntax-checks backend and browser JavaScript;
- syntax-checks inline scripts in index.html;
- verifies the voice endpoint and PCM format wiring;
- compiles the native Android debug APK.

## Required release tests

Do not merge or announce this as production-ready until all of these pass on a deployed staging or production build:

1. Confirm POST /api/voice/token returns a temporary token for gemini-3.8-live; if the account cannot use it, verify the documented 2.5 Live fallback.
2. Test the browser from a Syrian mobile network without VPN.
3. Test direct Gemini WebSocket connection and the Render relay fallback separately.
4. Confirm Arabic input and audible Arabic Gemini output over speaker and headset.
5. Speak while Gemini is responding and confirm barge-in stops playback promptly.
6. Test mute/unmute, end-call cleanup, and a second call in the same app session.
7. Leave a call active for at least 12 minutes and verify session resumption.
8. Simulate a silent model turn and verify the retry/fallback path.
9. Repeat the above in the native Android app on a physical device.
10. Review Render logs and Gemini API quota/usage after testing.

## Known operational constraint

The existing Render service is on the Free plan. A sleeping service can delay the first token request after inactivity. For a ministry-facing production launch that requires consistently fast call setup, use an always-on Render plan or ensure the backend is warmed before the call begins. Gemini Free Tier quotas are also limited; free access is not unlimited capacity.
