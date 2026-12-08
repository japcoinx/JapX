#!/usr/bin/env bash
set -euo pipefail

# Read-only AWS pre-deployment verification for JapX RDS PostgreSQL + existing VPC/ALB.
# This script NEVER creates, modifies, or deletes any AWS resources.

REGION="${AWS_REGION:-us-east-1}"
EXPECTED_ACCOUNT="588743268110"
VPC_ID="${VPC_ID:-vpc-0c55c1b2caade8cb9}"
ALB_ARN="${ALB_ARN:-arn:aws:elasticloadbalancing:us-east-1:588743268110:loadbalancer/app/JapX/e68d8490114a3811}"

command -v aws >/dev/null || { echo 'AWS CLI v2 is required.' >&2; exit 1; }

ACCOUNT="$(aws sts get-caller-identity --query Account --output text)"
if [[ "${ACCOUNT}" != "${EXPECTED_ACCOUNT}" ]]; then
  echo "STOP: Authenticated AWS account is ${ACCOUNT}, expected ${EXPECTED_ACCOUNT}." >&2
  exit 2
fi
echo "Verified AWS Account: ${ACCOUNT} (region=${REGION})"

echo
echo "=== 1. Existing VPC check (${VPC_ID}) ==="
aws ec2 describe-vpcs \
  --vpc-ids "${VPC_ID}" \
  --region "${REGION}" \
  --query 'Vpcs[].{VpcId:VpcId,CidrBlock:CidrBlock,State:State,IsDefault:IsDefault}' \
  --output table

echo
echo "=== 2. Subnets & Route Table verification (do NOT trust MapPublicIpOnLaunch alone) ==="
SUBNET_IDS="$(aws ec2 describe-subnets \
  --filters "Name=vpc-id,Values=${VPC_ID}" \
  --region "${REGION}" \
  --query 'Subnets[].SubnetId' \
  --output text)"

MAIN_RTB="$(aws ec2 describe-route-tables \
  --filters "Name=vpc-id,Values=${VPC_ID}" "Name=association.main,Values=true" \
  --region "${REGION}" \
  --query 'RouteTables[0].RouteTableId' \
  --output text)"

for SUBNET in ${SUBNET_IDS}; do
  AZ="$(aws ec2 describe-subnets --subnet-ids "${SUBNET}" --region "${REGION}" --query 'Subnets[0].AvailabilityZone' --output text)"
  MAP_PUB="$(aws ec2 describe-subnets --subnet-ids "${SUBNET}" --region "${REGION}" --query 'Subnets[0].MapPublicIpOnLaunch' --output text)"
  EXPLICIT_RTB="$(aws ec2 describe-route-tables \
    --filters "Name=association.subnet-id,Values=${SUBNET}" \
    --region "${REGION}" \
    --query 'RouteTables[0].RouteTableId' \
    --output text)"
  EFFECTIVE_RTB="${EXPLICIT_RTB}"
  if [[ -z "${EFFECTIVE_RTB}" || "${EFFECTIVE_RTB}" == "None" ]]; then
    EFFECTIVE_RTB="${MAIN_RTB}"
  fi
  IGW_ROUTES="$(aws ec2 describe-route-tables \
    --route-table-ids "${EFFECTIVE_RTB}" \
    --region "${REGION}" \
    --query 'RouteTables[0].Routes[?GatewayId!=null && starts_with(GatewayId, `igw-`)].DestinationCidrBlock' \
    --output text)"
  NAT_ROUTES="$(aws ec2 describe-route-tables \
    --route-table-ids "${EFFECTIVE_RTB}" \
    --region "${REGION}" \
    --query 'RouteTables[0].Routes[?NatGatewayId!=null].DestinationCidrBlock' \
    --output text)"

  CLASSIFICATION="PRIVATE (no igw route)"
  if [[ -n "${IGW_ROUTES}" && "${IGW_ROUTES}" != "None" ]]; then
    CLASSIFICATION="PUBLIC (routes to igw: ${IGW_ROUTES}) -- DO NOT USE FOR RDS/PRIVATE ECS"
  fi
  echo "Subnet=${SUBNET} AZ=${AZ} MapPublicIpOnLaunch=${MAP_PUB} RouteTable=${EFFECTIVE_RTB} NatRoutes=${NAT_ROUTES:-none} -> ${CLASSIFICATION}"
done

echo
echo "=== 3. VPC Endpoints for private ECS (ECR, S3, Logs, SecretsManager) ==="
aws ec2 describe-vpc-endpoints \
  --filters "Name=vpc-id,Values=${VPC_ID}" \
  --region "${REGION}" \
  --query 'VpcEndpoints[].{Id:VpcEndpointId,Service:ServiceName,Type:VpcEndpointType,State:State}' \
  --output table

echo
echo "=== 4. Existing JapX ALB Security Groups, Listeners & Listener Rules ==="
aws elbv2 describe-load-balancers \
  --load-balancer-arns "${ALB_ARN}" \
  --region "${REGION}" \
  --query 'LoadBalancers[0].{Name:LoadBalancerName,Scheme:Scheme,VpcId:VpcId,SecurityGroups:SecurityGroups,DNSName:DNSName}' \
  --output table

LISTENER_ARNS="$(aws elbv2 describe-listeners \
  --load-balancer-arn "${ALB_ARN}" \
  --region "${REGION}" \
  --query 'Listeners[].ListenerArn' \
  --output text)"

for L_ARN in ${LISTENER_ARNS}; do
  echo
  echo "Listener: ${L_ARN}"
  aws elbv2 describe-listeners \
    --listener-arns "${L_ARN}" \
    --region "${REGION}" \
    --query 'Listeners[0].{Port:Port,Protocol:Protocol,DefaultActions:DefaultActions}' \
    --output json
  aws elbv2 describe-rules \
    --listener-arn "${L_ARN}" \
    --region "${REGION}" \
    --query 'Rules[].{Priority:Priority,Conditions:Conditions,Actions:Actions[].{Type:Type,TargetGroupArn:TargetGroupArn}}' \
    --output json
done
