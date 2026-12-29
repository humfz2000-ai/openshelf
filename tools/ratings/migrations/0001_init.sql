CREATE TABLE votes (
  app TEXT NOT NULL,
  install TEXT NOT NULL,
  works INTEGER NOT NULL,
  brand TEXT NOT NULL,
  model TEXT NOT NULL,
  sdk INTEGER NOT NULL,
  ip TEXT NOT NULL,
  day TEXT NOT NULL,
  PRIMARY KEY (app, install)
) WITHOUT ROWID;

CREATE INDEX votes_ip ON votes (ip, day);
CREATE INDEX votes_install ON votes (install, day);

CREATE TABLE tally (
  app TEXT NOT NULL,
  brand TEXT NOT NULL,
  yes INTEGER NOT NULL DEFAULT 0,
  no INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (app, brand)
) WITHOUT ROWID;
