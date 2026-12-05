# Changelog

## V1.1 — Aurora DSQL (`us-east-1`) integration
- Aligned default AWS region (`us-east-1`) and CloudFormation stack with existing Aurora DSQL cluster `dsql-cluster-1` (`xjujcv7wb5dfmxb5mz7zugk6si`, endpoint `xjujcv7wb5dfmxb5mz7zugk6si.dsql.us-east-1.on.aws`).
- Added scoped IAM `dsql:DbConnect`, `dsql:DbConnectAdmin`, and `dsql:GetCluster` permissions to `japx-ecs-task-role` so ECS Fargate tasks authenticate without static database passwords, while retaining optional `rds-postgres` mode.
- Updated `scripts/aws-preflight.sh` to verify Aurora DSQL cluster readiness in `us-east-1`.

## V1 — Initial AWS deployment starter
- Added CloudFormation infrastructure template, multi-stage Java 17 / Maven / FFmpeg Dockerfile, and ECR build/push scripts.
- Documented confirmed Vibely feed/video/S3 APIs and Android cloud storage integration.
- Kept deployment credentials out of the repository and Android APK.
