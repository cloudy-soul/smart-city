ALTER TABLE userses ADD COLUMN employer_company_id bigint REFERENCES companies(id);
CREATE INDEX userses_employer_company_idx ON userses(employer_company_id);
