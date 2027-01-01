CREATE TABLE posting_period_lock (
  company_id BIGINT NOT NULL,
  locked_through DATE NOT NULL,
  locked_at TIMESTAMP WITH TIME ZONE NOT NULL,
  locked_by VARCHAR(255) NOT NULL,
  PRIMARY KEY (company_id, locked_through),
  FOREIGN KEY (company_id) REFERENCES company(id)
);
