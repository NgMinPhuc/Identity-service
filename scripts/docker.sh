#!/bin/sh
# Docker helper — run from project root

CMD=$1
ARG2=$2
ARG3=$3

case "$CMD" in
  ps)
    docker ps
    ;;
  ps-all)
    docker ps -a
    ;;
  logs)
    docker logs -f "$ARG2"
    ;;
  shell)
    SHELL_BIN=${ARG3:-/bin/sh}
    docker exec -it "$ARG2" "$SHELL_BIN"
    ;;
  build)
    docker build -t "${ARG2}:${ARG3}" .
    ;;
  run)
    docker run -d -p 8080:8080 --name identity_service "$ARG2"
    ;;
  prune)
    docker system prune
    ;;
  vol-prune)
    docker volume prune
    ;;
  up)
    docker compose up -d
    ;;
  down)
    docker compose down
    ;;
  compose-ps)
    docker compose ps
    ;;
  compose-logs)
    docker compose logs -f
    ;;
  flyway-history)
    docker exec -it identity-service-postgres psql -U nguyenminphuc -d identity_service_db -c "SELECT * FROM flyway_schema_history;"
    ;;
  *)
    echo "Usage: $0 <command> [args]"
    echo ""
    echo "  ps                          docker ps"
    echo "  ps-all                      docker ps -a"
    echo "  logs      <container>       docker logs -f <container>"
    echo "  shell     <container> [bash]  docker exec -it <container> /bin/sh"
    echo "  build     <name> <tag>      docker build -t <name>:<tag> ."
    echo "  run       <image>           docker run -d -p 8080:8080 --name identity_service <image>"
    echo "  prune                       docker system prune"
    echo "  vol-prune                   docker volume prune"
    echo "  up                          docker compose up -d"
    echo "  down                        docker compose down"
    echo "  compose-ps                  docker compose ps"
    echo "  compose-logs                docker compose logs -f"
    echo "  flyway-history              View Flyway migration history in PostgreSQL"
    exit 1
    ;;
esac
