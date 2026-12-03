ALTER TABLE users_roles DROP CONSTRAINT users_roles_roles_check;
ALTER TABLE users_roles ADD CONSTRAINT users_roles_roles_check CHECK (roles BETWEEN 0 AND 5);

ALTER TABLE jobs ADD COLUMN employer_id bigint REFERENCES userses(id);
CREATE INDEX jobs_employer_idx ON jobs(employer_id);
ALTER TABLE jobs ADD COLUMN closed boolean NOT NULL DEFAULT false;
