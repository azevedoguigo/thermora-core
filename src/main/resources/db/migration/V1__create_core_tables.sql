CREATE TABLE users
(
    id            UUID PRIMARY KEY,
    name          VARCHAR(100)             NOT NULL,
    email         VARCHAR(150)             NOT NULL,
    password_hash VARCHAR(255)             NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE teams
(
    id        UUID PRIMARY KEY,
    name      VARCHAR(100)             NOT NULL,
    owner_id  UUID                     NOT NULL REFERENCES users (id),
    create_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE team_members
(
    id        UUID PRIMARY KEY,
    team_id   UUID                     NOT NULL REFERENCES teams (id) ON DELETE CASCADE,
    user_id   UUID                     NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role      VARCHAR(20)              NOT NULL,
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (team_id, user_id)
);

CREATE TABLE invites
(
    id            UUID PRIMARY KEY,
    team_id       UUID                     NOT NULL REFERENCES teams (id) ON DELETE CASCADE,
    invited_by_id UUID                     NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code          VARCHAR(36)              NOT NULL UNIQUE,
    status        VARCHAR(20)              NOT NULL,
    expires_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);