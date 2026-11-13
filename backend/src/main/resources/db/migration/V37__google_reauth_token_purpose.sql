-- T24e: the nonce of the Google re-authentication that confirms an account deletion lives in account_tokens
-- (hash, expiry, single use, one live token per user and purpose) with its own purpose.
ALTER TABLE account_tokens DROP CONSTRAINT ck_account_tokens_purpose;
ALTER TABLE account_tokens ADD CONSTRAINT ck_account_tokens_purpose
    CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD', 'CHANGE_EMAIL', 'GOOGLE_REAUTH'));
