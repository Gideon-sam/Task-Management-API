#!/bin/bash
# Removes everything create-load-balancer.sh made. The EC2 server, nginx, the app and RDS are not touched,
# and http://13.238.83.116:9001 keeps working.
export MSYS_NO_PATHCONV=1
AWS="/c/Program Files/Amazon/AWSCLIV2/aws.exe"
SERVER_SG=sg-09a5baa7ac9468350

ALB=$("$AWS" elbv2 describe-load-balancers --names growfin-alb --query "LoadBalancers[0].LoadBalancerArn" --output text)
"$AWS" elbv2 delete-load-balancer --load-balancer-arn $ALB          # its listener goes with it
"$AWS" elbv2 wait load-balancers-deleted --load-balancer-arns $ALB
echo "load balancer deleted"

TG=$("$AWS" elbv2 describe-target-groups --names growfin-tg --query "TargetGroups[0].TargetGroupArn" --output text)
"$AWS" elbv2 delete-target-group --target-group-arn $TG
echo "target group deleted"

ALB_SG=$("$AWS" ec2 describe-security-groups --filters Name=group-name,Values=growfin-alb-sg --query "SecurityGroups[0].GroupId" --output text)
"$AWS" ec2 revoke-security-group-ingress --group-id $SERVER_SG --protocol tcp --port 9001 --source-group $ALB_SG > /dev/null
sleep 30   # AWS needs a moment after the ALB is gone before its security group can be deleted
"$AWS" ec2 delete-security-group --group-id $ALB_SG
echo "security group deleted"
