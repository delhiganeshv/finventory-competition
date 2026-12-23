<!-- SECTION: FEATURE.AUTHENTICATION.OVERVIEW -->
# Authentication, security and biometric locking

Keywords: authentication, Google Sign-In, Spring Security, user, ownership, token, biometric, credential
Dependencies: CORE.VALIDATION

Status: planned, P0. Google-only authentication uses Spring Security OAuth2/OIDC with basic identity scopes. Tie the local user record to the validated Google subject. Use secure server-side sessions, HttpOnly cookies and CSRF protection. Validate ownership and every linked resource on the server. Never expose secrets or API keys in frontend code. An explicitly isolated development-only test identity may support local work; production disables it and fails closed if credentials are missing. Actual Google OAuth and deployment verification remain pending for M07. Native sign-in, secure native storage and biometric locking remain deferred with Android/Electron; define credential lifecycle at that time. No authentication implementation exists yet.
<!-- END_SECTION: FEATURE.AUTHENTICATION.OVERVIEW -->
