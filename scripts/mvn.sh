#!/bin/sh
# Maven helper — run from project root

CMD=$1

case "$CMD" in
  run)
    if [ -f ".env.local" ]; then
      set -a; . ./.env.local; set +a
    elif [ -f ".env" ]; then
      set -a; . ./.env; set +a
    fi
    ./mvnw spring-boot:run
    ;;
  install)
    ./mvnw clean install
    ;;
  package)
    ./mvnw package
    ;;
  clean)
    ./mvnw clean
    ;;
  compile)
    ./mvnw compile
    ;;
  test)
    ./mvnw test
    ;;
  spotless)
    ./mvnw spotless:apply
    ;;
  proto)
    ./mvnw protobuf:generate
    ;;
  deps)
    ./mvnw dependency:tree
    ;;
  install-only)
    ./mvnw install
    ;;
  *)
    echo "Usage: $0 <command>"
    echo ""
    echo "  run           ./mvnw spring-boot:run"
    echo "  install       ./mvnw clean install"
    echo "  package       ./mvnw package"
    echo "  clean         ./mvnw clean"
    echo "  compile       ./mvnw compile"
    echo "  test          ./mvnw test"
    echo "  spotless      ./mvnw spotless:apply"
    echo "  proto         ./mvnw protobuf:generate"
    echo "  deps          ./mvnw dependency:tree"
    echo "  install-only  ./mvnw install"
    exit 1
    ;;
esac
