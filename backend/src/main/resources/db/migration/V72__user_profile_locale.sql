-- T131a (D-084): the interface language she chose in Ajustes → Idioma, so another device (and, from T131c, push and
-- emails) follow it. NULL while she has not chosen one: the app keeps the language of each browser, and the server will
-- fall back to Spanish. No CHECK: the list of languages lives in SupportedLocales.java, so adding one is not a migration.
ALTER TABLE user_profiles ADD COLUMN locale varchar(8);
