<!-- SECTION: FEATURE.AUTHENTICATION.OVERVIEW -->
# Authentication, security and biometric locking

Keywords: authentication, Google Sign-In, Spring Security, user, ownership, token, biometric, credential
Dependencies: CORE.VALIDATION

Status: M01-T03 backend foundation implemented, pending owner review. Google-only production authentication uses Spring Security OAuth2/OIDC and the validated Google subject with the `openid`, `email` and `profile` scopes. The `users` table holds an internal numeric ID, identity provider, provider subject, display name, optional verified email and UTC creation/update timestamps. A unique provider/subject constraint and transactional PostgreSQL upsert preserve the same ID on repeat login and email changes. Google tokens remain in server session memory; the database and API responses contain no provider tokens. The current-user response contains only `id`, `displayName` and `email`. `AuthenticatedUser.id()` supplies the trusted internal owner ID for future services. All application users have `ROLE_USER`.

The default configuration requires externally supplied `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`. Spring Security handles authorization, callback, OIDC validation, session fixation protection and logout. Sessions use HttpOnly, Secure, SameSite=Lax cookies with a 30-minute inactivity timeout. Fetch `/api/v1/auth/csrf` before state-changing requests (including development login and logout), send the returned header name and token, and fetch a fresh token after login and logout. Business routes require the USER role. Authentication and access-denied failures use the shared Problem Details contract.

The explicit `dev` profile binds the server to `127.0.0.1`, disables Secure cookies for local HTTP and supplies two fixed synthetic accounts (`demo-one`, `demo-two`) via Spring Security form authentication. Each synthetic account has its username as its local-only password. They use separate local identity subjects and database rows. `POST /api/v1/auth/dev-login` accepts form fields `username` and `password` plus CSRF. Arbitrary identities and production local-login fallback are unavailable. Combining `dev` and `prod` fails startup. PostgreSQL and Vite are also loopback-bound.

Actual Google OAuth, HTTPS cookies behind the deployment proxy, provider consent and deployment verification remain pending for M07. Automated verification uses mocked OIDC identities and real local Spring Security session workflows. Native sign-in, secure native storage and biometric locking remain deferred with Android/Electron; define credential lifecycle then. Future financial services must enforce owner-scoped resource queries and validate every linked resource on the server.
<!-- END_SECTION: FEATURE.AUTHENTICATION.OVERVIEW -->
