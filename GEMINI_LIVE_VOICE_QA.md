# Gemini Live voice rebuild

This branch adds a new speech-to-speech implementation. It does not deploy to production by itself.

## Architecture

- Browser and native Android clients capture mono PCM16 audio at 16 kHz.
- Gemini Live returns mono PCM16 audio at 24 kHz.
- The preferred transport is a short-lived, single-use Gemini one-time, origin-bound relay ticket issued by the Render backend. The API key never reaches the browser or Android app.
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

1. Confirm POST /api/voice/ticket returns a one-time ticket only for an approved Origin.
2. Confirm the WebSocket rejects missing Origin, unknown Origin, expired tickets, reused tickets, and tickets from a different IP.
3. Test the browser from a Syrian mobile network without VPN.
4. Test the authenticated relay from Android with the approved Origin header.
5. Confirm Arabic input and audible Arabic output over speaker and headset.
6. Speak while the assistant is responding and confirm barge-in stops playback promptly.
7. Test mute/unmute, end-call cleanup, voice switching, and a second call in the same app session.
8. Leave a call active for at least 12 minutes and verify session resumption.
9. Simulate a silent model turn and verify the retry/fallback path.
10. Repeat on a physical Android device and review Render logs and Gemini API quota/usage.

## Known operational constraint

The existing Render service is on the Free plan. A sleeping service can delay the first token request after inactivity. For a ministry-facing production launch that requires consistently fast call setup, use an always-on Render plan or ensure the backend is warmed before the call begins. Gemini Free Tier quotas are also limited; free access is not unlimited capacity.
