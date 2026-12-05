# Existing IAM role: JapX & Aurora DSQL Permissions

ARN supplied by the owner:
`arn:aws:iam::588743268110:role/JapX`

Existing Aurora DSQL cluster (`dsql-cluster-1` in `us-east-1`):
`arn:aws:dsql:us-east-1:588743268110:cluster/xjujcv7wb5dfmxb5mz7zugk6si`

Before using `JapX` for CI/CD, verify in IAM:
1. The role exists and its ARN matches exactly.
2. Its trust policy allows only the intended deployment principal (prefer IAM Identity Center or a dedicated CI OIDC principal; avoid trusting `*`).
3. Its permissions allow the deployment workflow to create/update the CloudFormation stack in `us-east-1`, read Aurora DSQL cluster metadata (`dsql:GetCluster`), push to `japx/vibely-backend` in ECR, and pass only the ECS task execution/task roles created by this stack.
4. It is not used as the ECS task role. The stack creates `japx-ecs-task-role` with least-privilege access scoped specifically to the S3 media bucket and `arn:aws:dsql:us-east-1:588743268110:cluster/xjujcv7wb5dfmxb5mz7zugk6si` (`dsql:DbConnect`, `dsql:DbConnectAdmin`).

Do not attach `AdministratorAccess` as a shortcut. Do not put long-lived AWS access keys or database passwords in the Android app, repository, ZIP, or chat.
