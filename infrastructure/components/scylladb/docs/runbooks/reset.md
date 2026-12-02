# Reset the message ScyllaDB

This deletes every message.

1. Stop the stack: `docker compose -p scylladb_chatter -f docker-compose.yml down`
2. Delete the data folder: `sudo rm -rf data/` (the files belong to the container's user)
3. Start again: `docker compose -p scylladb_chatter -f docker-compose.yml up -d`
4. Recreate the account and the keyspace: `./scripts/init.sh`
