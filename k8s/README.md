# CareerFlow on Kubernetes (local demo)

Full-stack local demo using [kind](https://kind.sigs.k8s.io/). **Not** the hybrid cloud path — see [docs/deployment.md](../docs/deployment.md).

## Layout

```
k8s/
├── namespace.yaml
├── config/           # ConfigMap + secrets template
├── infra/            # postgres, redis, kafka
├── apps/             # 8 backend services + frontend nginx
├── ingress/          # app/api.careerflow.local
└── scripts/          # kind-up.sh, kind-down.sh, port-forward.sh
```

## Quick start

```bash
./k8s/scripts/kind-up.sh
```

Add `/etc/hosts` entries printed by the script, then open http://app.careerflow.local.

Authentication uses Clerk (hosted). Set `CLERK_ISSUER_URI` in `k8s/config/configmap-env.yaml` and rebuild the frontend with your `VITE_CLERK_PUBLISHABLE_KEY`.

## Copilot LLM keys

```bash
kubectl create secret generic careerflow-secrets -n careerflow \
  --from-literal=GROQ_API_KEY=your-key --dry-run=client -o yaml | kubectl apply -f -
kubectl rollout restart deployment/copilot-service -n careerflow
```

## Teardown

```bash
./k8s/scripts/kind-down.sh
```

## Notes

- Images use `imagePullPolicy: Never` and are loaded via `kind load docker-image`.
- Postgres PVC persists until cluster delete.
- Ingress requires kind ingress-nginx addon (installed by `kind-up.sh`).
