#!/usr/bin/env bash
set -euo pipefail

REGION="${AWS_REGION:-us-east-1}"
API_ID="${API_ID:-ohq7kl23r2}"
PARENT_ID="${PARENT_ID:-bdwwsq}"
STAGE_NAME="${STAGE_NAME:-prod}"
ALB_ARN="${ALB_ARN:-arn:aws:elasticloadbalancing:us-east-1:588743268110:loadbalancer/app/JapX/e68d8490114a3811}"
ALB_DNS="${ALB_DNS:-JapX-505035222.us-east-1.elb.amazonaws.com}"
VPC_ID="${VPC_ID:-vpc-0c55c1b2caade8cb9}"
VPC_LINK_ID="${VPC_LINK_ID:-h9qc91}"

echo "Checking VPC Link ${VPC_LINK_ID} (${VPC_ID}) in ${REGION}..."
for attempt in $(seq 1 30); do
  LINK_STATUS="$(aws apigatewayv2 get-vpc-link \
    --vpc-link-id "$VPC_LINK_ID" \
    --region "$REGION" \
    --query 'VpcLinkStatus' \
    --output text 2>/dev/null || true)"
  if [[ "$LINK_STATUS" == "AVAILABLE" ]]; then
    break
  fi
  if [[ "$LINK_STATUS" == "FAILED" || "$LINK_STATUS" == "DELETING" ]]; then
    echo "ERROR: VPC Link ${VPC_LINK_ID} is in state ${LINK_STATUS}." >&2
    exit 1
  fi
  echo "VPC Link ${VPC_LINK_ID} status is ${LINK_STATUS:-UNKNOWN}; waiting (${attempt}/30)..."
  sleep 10
done

if [[ "${LINK_STATUS:-}" != "AVAILABLE" ]]; then
  echo "ERROR: VPC Link ${VPC_LINK_ID} is not AVAILABLE yet (current: ${LINK_STATUS:-UNKNOWN}). Re-run once AWS Console shows Available." >&2
  exit 1
fi

echo "Using VPC Link ID: ${VPC_LINK_ID} (AVAILABLE)"

PROXY_ID="$(aws apigateway get-resources \
  --rest-api-id "$API_ID" \
  --region "$REGION" \
  --query "items[?parentId=='${PARENT_ID}' && pathPart=='{proxy+}'].id | [0]" \
  --output text)"

if [[ -z "${PROXY_ID}" || "${PROXY_ID}" == "None" ]]; then
  PROXY_ID="$(aws apigateway create-resource \
    --rest-api-id "$API_ID" \
    --parent-id "$PARENT_ID" \
    --path-part '{proxy+}' \
    --region "$REGION" \
    --query id --output text)"
fi

echo "Proxy resource /Japx/{proxy+} ID: ${PROXY_ID}"

aws apigateway put-method \
  --rest-api-id "$API_ID" \
  --resource-id "$PROXY_ID" \
  --http-method ANY \
  --authorization-type NONE \
  --request-parameters method.request.path.proxy=true \
  --region "$REGION" >/dev/null

aws apigateway put-integration \
  --rest-api-id "$API_ID" \
  --resource-id "$PROXY_ID" \
  --http-method ANY \
  --type HTTP_PROXY \
  --integration-http-method ANY \
  --connection-type VPC_LINK \
  --connection-id "$VPC_LINK_ID" \
  --integration-target "$ALB_ARN" \
  --uri "http://${ALB_DNS}/{proxy}" \
  --request-parameters 'integration.request.path.proxy=method.request.path.proxy' \
  --passthrough-behavior WHEN_NO_MATCH \
  --region "$REGION" >/dev/null

aws apigateway create-deployment \
  --rest-api-id "$API_ID" \
  --stage-name "$STAGE_NAME" \
  --description "Wire /Japx/{proxy+} to ALB JapX via VPC Link ${VPC_LINK_ID}" \
  --region "$REGION" >/dev/null

echo "Deployed: https://${API_ID}.execute-api.${REGION}.amazonaws.com/${STAGE_NAME}/Japx/"
