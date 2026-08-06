#!/usr/bin/env bash
set -euo pipefail

# Fallback port-forwards when ingress is unavailable
kubectl port-forward -n careerflow svc/api-gateway 9000:9000 &
kubectl port-forward -n careerflow svc/frontend 5173:80 &
echo "Port forwards: gateway :9000, frontend :5173"
wait
