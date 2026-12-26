<!-- SECTION: FEATURE.SETTINGS.OVERVIEW -->
# User preferences and settings

Keywords: settings, preferences, profile, locale, currency, timezone, theme, accent, onboarding
Dependencies: DESIGN.THEME, ARCH.API

M01-T06 implements one PostgreSQL user_preferences row per identity. The V2 migration initializes existing users. Login creates missing rows in the identity transaction. Defaults are INR, Asia/Kolkata, English (language en), locale en-IN, SYSTEM, deep teal (#005151) and onboardingCompleted false. M01 supports English only.

All endpoints use the authenticated user ID. Writes require CSRF and a JSON object with exactly four fields. reportingCurrency is a three-letter uppercase code in the JVM currency registry with defined fraction digits. timezone must be a zone ID in the installed Java timezone database, including Asia/Kolkata and UTC. appearance is LIGHT, DARK or SYSTEM. accent is #RRGGBB, normalized to uppercase. Responses include those four fields plus language, locale and onboardingCompleted. The reporting selection affects display preferences only. No historical data or exchange rates are changed.

- GET /api/v1/users/me/preferences returns the current settings.
- PUT /api/v1/users/me/preferences replaces editable values and preserves completion.
- POST /api/v1/users/me/onboarding/complete takes the same input, locks the row, saves preferences and marks completion in one transaction. A repeated completion returns 409 BUSINESS_CONFLICT. The client reads the latest state to recover from a lost success response.

Successful requests return 200. Invalid input returns 400 Problem Details. The request excludes profile, ownership, locale and completion fields. Authentication and CSRF errors follow ARCH.API.

On sign-in or reload, the session waits for preferences. A failed read offers retry. Incomplete users enter /onboarding, choose currency, timezone and theme, then reach the dashboard after confirmation. Returning users bypass this step. Settings at /settings includes the read-only name and optional verified email, regional choices, light/dark/system and accent presets or a custom hex color. The shell provides sign-out and a theme shortcut. Selection lists use browser Intl data with the saved values and Indian defaults included. The server validates submissions.

The Pinia store applies confirmed theme and accent through the shared controller. Only appearance and accent are cached locally. Sign-out and session expiry clear the active user, settings and theme overrides. Late writes from a previous session cannot update the new store.

M02-T02 provides optional first-account creation. M02-T03 provides the separate Categories destination. Currency valuation, additional translations, app lock, notifications, sync, import/export and backup features follow their respective modules.
<!-- END_SECTION: FEATURE.SETTINGS.OVERVIEW -->
