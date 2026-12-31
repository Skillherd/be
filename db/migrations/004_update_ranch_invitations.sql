BEGIN;

LOCK TABLE ranch_invitations IN ACCESS EXCLUSIVE MODE;

DO $migration$
BEGIN
    IF EXISTS (SELECT 1 FROM ranch_invitations WHERE target_member_id IS NULL) THEN
        RAISE EXCEPTION 'Ranch invitations must have a target member before migration';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM ranch_invitations
        WHERE (accepted_at IS NULL) <> (accepted_by_member_id IS NULL)
           OR (accepted_by_member_id IS NOT NULL AND accepted_by_member_id IS DISTINCT FROM target_member_id)
    ) THEN
        RAISE EXCEPTION 'Ranch invitations contain incomplete or mismatched acceptance data';
    END IF;
END;
$migration$;

ALTER TABLE ranch_invitations
    ALTER COLUMN target_member_id SET NOT NULL,
    ADD COLUMN is_watched BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN watched_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN is_accepted BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE ranch_invitations
SET is_accepted = TRUE
WHERE accepted_at IS NOT NULL;

ALTER TABLE ranch_invitations
    DROP CONSTRAINT fk_ranch_invitations_accepter,
    DROP CONSTRAINT uk_ranch_invitations_token_hash,
    DROP COLUMN token_hash,
    DROP COLUMN accepted_by_member_id;

COMMIT;
