#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CLUSTER_NAME="${CLUSTER_NAME:-careerflow}"
BACKEND_SERVICES=(
  api-gateway
  user-service
  resume-service
  application-service
  interview-service
  notification-service
  copilot-service
)

echo "==> Creating kind cluster '${CLUSTER_NAME}' (skip if exists)"
if ! kind get clusters 2>/dev/null | grep -qx "${CLUSTER_NAME}"; then
  kind create cluster --name "${CLUSTER_NAME}"
fi

echo "==> Installing ingress-nginx"
kubectl apply -f https://raw.githubusercontent.com/kubernetes/ingress-nginx/main/deploy/static/provider/kind/deploy.yaml
kubectl wait --namespace ingress-nginx \
  --for=condition=ready pod \
  --selector=app.kubernetes.io/component=controller \
  --timeout=180s

echo "==> Building backend images"
for svc in "${BACKEND_SERVICES[@]}"; do
  docker build --build-arg "SERVICE=${svc}" -t "careerflow/${svc}:local" "${ROOT}/backend"
  kind load docker-image "careerflow/${svc}:local" --name "${CLUSTER_NAME}"
done

echo "==> Building frontend image"
docker build \
  --build-arg VITE_CLERK_PUBLISHABLE_KEY=pk_test_CHANGE_ME \
  --build-arg VITE_API_BASE_URL=http://api.careerflow.local \
  -t careerflow/frontend:local \
  "${ROOT}/frontend"
kind load docker-image careerflow/frontend:local --name "${CLUSTER_NAME}"

echo "==> Applying manifests"
kubectl apply -f "${ROOT}/k8s/namespace.yaml"
kubectl apply -f "${ROOT}/k8s/config/configmap-env.yaml"
kubectl apply -f "${ROOT}/k8s/config/secrets.example.yaml"
kubectl apply -f "${ROOT}/k8s/infra/"

kubectl apply -f "${ROOT}/k8s/apps/"
kubectl apply -f "${ROOT}/k8s/ingress/"

cat <<EOF

Cluster ready. Add to /etc/hosts:
  127.0.0.1 app.careerflow.local api.careerflow.local

Open:
  http://app.careerflow.local
  http://api.careerflow.local/actuator/health/readiness

Set CLERK_ISSUER_URI and VITE_CLERK_PUBLISHABLE_KEY in k8s/config/configmap-env.yaml
and rebuild the frontend image with your Clerk publishable key.

Set GROQ_API_KEY for copilot:
  kubectl create secret generic careerflow-secrets -n careerflow \\
    --from-literal=GROQ_API_KEY=your-key --dry-run=client -o yaml | kubectl apply -f -
  kubectl rollout restart deployment/copilot-service -n careerflow
EOF
