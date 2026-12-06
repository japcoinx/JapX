# JapX AWS Deployment Integration Pack V1

**Primary Region:** AWS `us-east-1` (US East N. Virginia, aligned with Aurora DSQL `dsql-cluster-1`)  
**Account:** `588743268110`  
**Supplied IAM role:** `arn:aws:iam::588743268110:role/JapX`  
**Aurora DSQL Cluster:** `dsql-cluster-1` (`xjujcv7wb5dfmxb5mz7zugk6si`)  
**Aurora DSQL Endpoint:** `xjujcv7wb5dfmxb5mz7zugk6si.dsql.us-east-1.on.aws`  
**Aurora DSQL ARN:** `arn:aws:dsql:us-east-1:588743268110:cluster/xjujcv7wb5dfmxb5mz7zugk6si`  
**REST API Gateway (`ohq7kl23r2`):** `https://ohq7kl23r2.execute-api.us-east-1.amazonaws.com/prod/Japx`  
**REST API Gateway ARN:** `arn:aws:apigateway:us-east-1::/restapis/ohq7kl23r2` (`PARENT_ID=bdwwsq`, `/Japx/{proxy+}`)  
**VPC Link (`Japx`):** `h9qc91` (`vpc-0c55c1b2caade8cb9`)  
**ALB (`JapX`):** `http://JapX-505035222.us-east-1.elb.amazonaws.com`  
**ALB ARN:** `arn:aws:elasticloadbalancing:us-east-1:588743268110:loadbalancer/app/JapX/e68d8490114a3811`  
**API hostname (future upgrade):** `api.japx.app` (optional — JapX Android defaults directly to the REST API Gateway endpoint above with one-tap fallback to Direct ALB)

This is an infrastructure and deployment starter pack prepared for the `JapX` Android app and `Vibely` Spring Boot backend. It contains **no** long-lived AWS credentials, and the Android app never connects directly to Aurora DSQL—it talks exclusively to `https://ohq7kl23r2.execute-api.us-east-1.amazonaws.com/prod/Japx/` (or `http://JapX-505035222.us-east-1.elb.amazonaws.com/`, or custom domain `https://api.japx.app/` later) and presigned S3 URLs.

## Files
- `infra/japx-aws.yaml` — CloudFormation starter for VPC, public ALB, private ECS Fargate tasks, Aurora DSQL IAM database integration (plus optional `rds-postgres` mode), encrypted private S3 bucket, Secrets Manager secrets, and CloudWatch logs.
- `backend/Dockerfile.aws` — Maven build + Java 17 runtime + FFmpeg.
- `scripts/aws-preflight.sh` — checks the current AWS CLI account, selected region (`us-east-1`), existence of `JapX` IAM role, and status of `dsql-cluster-1`.
- `scripts/build-and-push.sh` — creates ECR repository if needed, builds, and pushes backend image.
- `scripts/wire-apigateway-alb.sh` — waits for VPC Link `h9qc91` (`vpc-0c55c1b2caade8cb9`) to become `AVAILABLE`, connects REST API Gateway `ohq7kl23r2` (`/Japx/{proxy+}` under `bdwwsq`) to ALB `JapX` (`JapX-505035222.us-east-1.elb.amazonaws.com`), and deploys the `prod` stage.
- `iam/JapX-role-review.md` — IAM verification checklist for the deployment role and ECS TaskRole.
- `docs/API-INTEGRATION.md` — confirmed Vibely endpoints and JapX Android integration requirements.
- `android/Integration-Checklist.md` — Android integration checklist.

## Architecture decisions
- **Aurora DSQL (`dsql-cluster-1`, `us-east-1`)**: The active Aurora DSQL cluster connects to ECS Fargate tasks using short-lived IAM auth tokens (`dsql:DbConnectAdmin` / `dsql:DbConnect` granted to `japx-ecs-task-role`), eliminating static database passwords.
- **Database Compatibility Note**: If Vibely's existing Flyway migrations rely on traditional PostgreSQL foreign keys, triggers, or transactional DDL+DML blocks not supported by Aurora DSQL, set parameter `DatabaseMode=rds-postgres` when deploying CloudFormation (or update the Vibely migrations/connector for Aurora DSQL compatibility).
- **Compute & Edge**: ECS tasks run in private subnets; the ALB is public and routes directly over HTTP when `CertificateArn` is omitted (pre-domain setup) or redirects/terminates HTTPS once an ACM certificate is supplied.
- **Storage**: S3 blocks all public access, uses AES-256 server-side encryption, and configures an `AbortIncompleteMultipartUpload` lifecycle rule (7 days). ECS tasks use their IAM task role (no static AWS keys).
- **Auth & Caching**: Redis (`APP_REDIS_ENABLED=false`) and OAuth (`APP_OAUTH2_ENABLED=false`) start disabled until explicitly configured.

## Before deployment
1. Install AWS CLI v2 and Docker, and authenticate locally using AWS IAM Identity Center or your approved `JapX` role. Never paste access keys into chat or commit them.
2. Extract `Vibely-main.zip` to a local directory.
3. Run `AWS_REGION=us-east-1 bash scripts/aws-preflight.sh`.
4. **Critical:** Review Flyway migrations V1–V107 before production. Do not launch with demo seed accounts (`admin@gmail.com`, `user@gmail.com`) enabled; add a reviewed forward migration to disable/rotate them before opening registration.
5. Build/push the image with `scripts/build-and-push.sh`, then deploy `infra/japx-aws.yaml` (omit `CertificateArn` until you upgrade to `api.japx.app`).
6. Copy the `ApiUrl` / `LoadBalancerDnsName` stack output into **Profile -> Settings -> AWS Cloud Storage** (or **Media Studio -> AWS Cloud Connection** or AI Studio Secrets `API_BASE_URL`).

## Deploy CloudFormation (Pre-Domain Direct AWS Connection)
```bash
aws cloudformation deploy \
  --region us-east-1 \
  --stack-name japx-production \
  --template-file infra/japx-aws.yaml \
  --capabilities CAPABILITY_NAMED_IAM \
  --parameter-overrides \
    ImageUri='588743268110.dkr.ecr.us-east-1.amazonaws.com/japx/vibely-backend:initial' \
    DatabaseMode='aurora-dsql' \
    DsqlClusterEndpoint='xjujcv7wb5dfmxb5mz7zugk6si.dsql.us-east-1.on.aws' \
    DsqlClusterArn='arn:aws:dsql:us-east-1:588743268110:cluster/xjujcv7wb5dfmxb5mz7zugk6si'
```

When ready to upgrade to `https://api.japx.app`, request/validate an ACM certificate in `us-east-1` and re-run `aws cloudformation deploy` adding `CertificateArn='...'` (and optional `HostedZoneId='...'`).
