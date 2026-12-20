#!/bin/bash
# Installed on the EC2 server as /usr/local/bin/growfin-deploy.
# GitHub Actions' deploy key may run only this command: it sends the new JAR on stdin.
# The script swaps the JAR, restarts the API, and restores the previous JAR if the API does not come back.
set -euo pipefail

APP=/opt/growfin/task-management-api.jar
NEW=$(mktemp /tmp/growfin-new-XXXXXX.jar)
trap 'rm -f "$NEW"' EXIT

cat > "$NEW"
if [ "$(head -c 2 "$NEW")" != "PK" ] || [ "$(stat -c %s "$NEW")" -lt 1000000 ]; then
    echo "The upload is not a Spring Boot JAR. Nothing was changed."
    exit 1
fi

sudo cp -p "$APP" "$APP.previous"
sudo install -o growfin -g growfin -m 640 "$NEW" "$APP"
sudo systemctl restart growfin-task-api

for _ in $(seq 1 40); do
    if curl -fs -o /dev/null http://localhost:8081/actuator/health; then
        echo "Deployed. The API is healthy on port 8081 (nginx serves it on 9001)."
        exit 0
    fi
    sleep 3
done

echo "The new version did not answer within 2 minutes. Restoring the previous version."
sudo install -o growfin -g growfin -m 640 "$APP.previous" "$APP"
sudo systemctl restart growfin-task-api
exit 1
