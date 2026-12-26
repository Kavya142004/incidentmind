ALTER TABLE incidents
  ADD COLUMN meaning VARBINARY(1536),       -- 384 numbers of the sentence network, 4 bytes each
  ADD COLUMN waiting_since DATETIME(6);     -- the clock stands still while the reporter has to answer

-- Normal incidents have their deadline in working hours, and nobody works on these days
CREATE TABLE holidays (
  day DATE PRIMARY KEY,
  name VARCHAR(80) NOT NULL
);
