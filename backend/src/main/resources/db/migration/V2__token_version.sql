-- Phase 5: revoke existing sessions when a password changes.
-- Every JWT carries the version it was issued under ("ver" claim); changing the password increments it,
-- so JwtAuthenticationFilter rejects all older tokens. Existing rows start at 0, matching tokens without the claim.
ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0 AFTER onboarding_completed;
