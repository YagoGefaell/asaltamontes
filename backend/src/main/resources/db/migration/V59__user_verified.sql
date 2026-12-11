-- T77 (D-070, D-077): the ✓ of a verified account, the same seal as a verified community. NULL = not verified.
-- Only the administration sets it (POST /api/admin/users/{username}/verify); existing accounts stay unverified.
ALTER TABLE users ADD COLUMN verified_at timestamp(6);
