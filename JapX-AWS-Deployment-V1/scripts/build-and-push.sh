#!/usr/bin/env bash
set -euo pipefail

REGION="${AWS_REGION:-us-east-1}"
ACCOUNT="$(aws sts get-caller-identity --query Account --output text)"
REPOSITORY="${ECR_REPOSITORY:-japx/vibely-backend}"
TAG="${IMAGE_TAG:-initial}"
VIBELY_ROOT="${VIBELY_ROOT:-}"
DOCKERFILE="${DOCKERFILE:-}"

if [[ -z "${VIBELY_ROOT}" || ! -f "${VIBELY_ROOT}/backend/pom.xml" ]]; then
  echo 'Set VIBELY_ROOT to the extracted Vibely-main directory.' >&2
  exit 2
fi

if [[ -z "${DOCKERFILE}" ]]; then
  echo 'Set DOCKERFILE to the full path of backend/Dockerfile.aws from this package.' >&2
  exit 2
fi

aws ecr describe-repositories --repository-names "${REPOSITORY}" --region "${REGION}" >/dev/null 2>&1 || \
  aws ecr create-repository --repository-name "${REPOSITORY}" \
    --image-scanning-configuration scanOnPush=true \
    --encryption-configuration encryptionType=AES256 \
    --region "${REGION}" >/dev/null

REGISTRY="${ACCOUNT}.dkr.ecr.${REGION}.amazonaws.com"
IMAGE_URI="${REGISTRY}/${REPOSITORY}:${TAG}"

aws ecr get-login-password --region "${REGION}" | docker login --username AWS --password-stdin "${REGISTRY}"
docker build --pull -f "${DOCKERFILE}" -t "${IMAGE_URI}" "${VIBELY_ROOT}/backend"
docker push "${IMAGE_URI}"

echo
echo "Image pushed: ${IMAGE_URI}"
echo 'Use this exact ImageUri parameter when deploying infra/japx-aws.yaml.'
