BEGIN;

LOCK TABLE ranch_invitations IN ACCESS EXCLUSIVE MODE;

DO $migration$
BEGIN
    IF EXISTS (SELECT 1 FROM ranch_invitations WHERE target_member_id IS NULL) THEN
        RAISE EXCEPTION 'Ranch invitations must have a target member before migration';
    END IF;

    IF EXISTS (
        SELECT 1 FROM pg_attribute
        WHERE attrelid = 'ranch_invitations'::regclass
          AND attname = 'accepted_by_member_id'
          AND NOT attisdropped
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM ranch_invitations
            WHERE (accepted_at IS NULL) <> (accepted_by_member_id IS NULL)
               OR (accepted_by_member_id IS NOT NULL AND accepted_by_member_id IS DISTINCT FROM target_member_id)
        ) THEN
            RAISE EXCEPTION 'Ranch invitations contain incomplete or mismatched acceptance data';
        END IF;
    END IF;
END;
$migration$;

ALTER TABLE ranch_invitations
    ALTER COLUMN target_member_id SET NOT NULL,
    ADD COLUMN IF NOT EXISTS is_watched BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS watched_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS is_accepted BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE ranch_invitations
SET is_accepted = TRUE
WHERE accepted_at IS NOT NULL AND is_accepted IS DISTINCT FROM TRUE;

ALTER TABLE ranch_invitations
    DROP COLUMN IF EXISTS token_hash,
    DROP COLUMN IF EXISTS accepted_by_member_id;

COMMIT;
