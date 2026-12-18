-- The backend tests delete rows, so they run against their own database (see backend/pom.xml).
-- Postgres runs this once, when the data volume is first created.
CREATE DATABASE deepmove_test;
