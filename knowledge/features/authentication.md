<!-- SECTION: FEATURE.AUTHENTICATION.OVERVIEW -->
# Authentication, security and biometric locking

Keywords: authentication, Google Sign-In, Spring Security, user, ownership, token, biometric, credential
Dependencies: CORE.VALIDATION

Status: planned. Google Sign-In and Spring Security authentication, per-user financial data isolation, backend validation and secure credential storage are requested core. Platform biometric lock, where supported, is follow-on. Never expose secrets or API keys in frontend code.

Proposed identity ties a local user record to the validated Google subject. Proposed browser authentication uses secure HttpOnly cookies. Installed clients use short-lived access credentials with protected refresh credentials. Exact native sign-in and credential lifecycle must be confirmed in the identity module. Platform locking gates local access to an existing authenticated session. Confirm Google Cloud project and demo hosting availability under DECISION.AUTHENTICATION. No authentication implementation exists yet.
<!-- END_SECTION: FEATURE.AUTHENTICATION.OVERVIEW -->
