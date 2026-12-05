#!/usr/bin/env bash
set -euo pipefail

EXPECTED_ACCOUNT="588743268110"
EXPECTED_ROLE_ARN="arn:aws:iam::588743268110:role/JapX"
EXPECTED_DSQL_CLUSTER_ID="xjujcv7wb5dfmxb5mz7zugk6si"
EXPECTED_DSQL_ARN="arn:aws:dsql:us-east-1:588743268110:cluster/xjujcv7wb5dfmxb5mz7zugk6si"
REGION="${AWS_REGION:-us-east-1}"

command -v aws >/dev/null || { echo 'AWS CLI v2 is required.' >&2; exit 1; }

ACCOUNT="$(aws sts get-caller-identity --query Account --output text)"
CALLER="$(aws sts get-caller-identity --query Arn --output text)"
echo "Authenticated caller: ${CALLER}"

if [[ "${ACCOUNT}" != "${EXPECTED_ACCOUNT}" ]]; then
  echo "STOP: AWS credentials point to account ${ACCOUNT}, expected ${EXPECTED_ACCOUNT}." >&2
  exit 2
fi

aws ec2 describe-availability-zones --region "${REGION}" --query 'AvailabilityZones[?State==`available`].ZoneName' --output text >/dev/null

ROLE_ARN="$(aws iam get-role --role-name JapX --query 'Role.Arn' --output text 2>/dev/null || true)"
if [[ -z "${ROLE_ARN}" || "${ROLE_ARN}" == "None" ]]; then
  echo 'The role JapX was not found or this caller cannot read it. Check IAM in the AWS Console.' >&2
  exit 3
fi

if [[ "${ROLE_ARN}" != "${EXPECTED_ROLE_ARN}" ]]; then
  echo "STOP: role ARN differs from the ARN supplied: ${ROLE_ARN}" >&2
  exit 4
fi

DSQL_STATUS="$(aws dsql get-cluster --identifier "${EXPECTED_DSQL_CLUSTER_ID}" --region us-east-1 --query 'status' --output text 2>/dev/null || true)"
if [[ -n "${DSQL_STATUS}" && "${DSQL_STATUS}" != "None" ]]; then
  echo "Verified Aurora DSQL cluster (${EXPECTED_DSQL_ARN}): ${DSQL_STATUS}"
else
  echo "WARNING: Could not read Aurora DSQL cluster ${EXPECTED_DSQL_CLUSTER_ID} in us-east-1; verify caller IAM includes dsql:GetCluster." >&2
fi

echo "Verified role exists: ${ROLE_ARN}"
echo "Region available: ${REGION}"
echo 'NOTE: existence is not proof of trust policy or deployment permissions. Review its trust relationship and attached policies in IAM.'
