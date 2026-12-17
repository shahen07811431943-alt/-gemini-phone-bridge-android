# وكيل المراسلات الذكي

Android app with two on-device intake paths:
1. Notification listener for incoming message previews and supported quick-reply actions.
2. Accessibility service for text exposed by the currently open conversation UI in supported messaging apps.

## Accessibility connector (first phase)
Supported package IDs: WhatsApp, WhatsApp Business, Facebook Messenger, Instagram, Telegram.
It reads only visible accessibility-node text from the active app window. It does not access private app databases, hidden chats, closed conversations, encrypted stores, or messages the app does not expose to Android accessibility.
Because generic UI text does not reliably identify incoming versus outgoing bubbles, screen-observed content is saved as OBSERVED and used to generate a draft. This path never auto-sends. Notification quick-reply remains a separate path and is subject to the messaging app exposing a RemoteInput action.
Enable both Notification Access and Accessibility service from the app's setup buttons. Android requires the user to grant these permissions manually.

## Privacy and safety
- The accessibility service only processes the listed messaging packages.
- Visible conversation text may be sent to the configured Gemini API when generating a draft.
- Do not use this on conversations or accounts without appropriate consent.
- Memory remains in the app's local SQLite database; clear it from the app settings.
- Automatic replies remain disabled by default; sensitive topics are held as drafts.

## Gemini
Main model default: `gemini-3.8-flash`
Quick model default: `gemini-3.5-flash-lite`
