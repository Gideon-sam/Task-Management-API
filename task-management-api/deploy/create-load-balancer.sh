#!/bin/bash
# Puts an AWS Application Load Balancer (ALB) in front of the EC2 server:
#
#   Internet --> ALB (port 80) --> nginx on EC2 (port 9001, rate limit) --> app (8081) --> RDS
#
# Run once from Git Bash after "aws configure". It creates 4 things:
#   1. growfin-alb-sg : firewall for the ALB, lets anyone in on port 80
#   2. growfin-tg     : the "target group", the list of servers the ALB sends traffic to (our one EC2)
#   3. growfin-alb    : the load balancer itself, in 3 availability zones
#   4. a listener     : "requests on port 80 go to growfin-tg"
# delete-load-balancer.sh removes them all again.
set -e
export MSYS_NO_PATHCONV=1     # stop Git Bash turning "/actuator/health" into a Windows path
AWS="/c/Program Files/Amazon/AWSCLIV2/aws.exe"

VPC=vpc-06b99d7d9b70517d2
INSTANCE=i-0911676d777a0ac40                # the EC2 server
SERVER_SG=sg-09a5baa7ac9468350              # the server's firewall (launch-wizard-1)
SUBNETS="subnet-0adc3d27f813f25b0 subnet-0e50a0ede758aa12c subnet-0905493a66991d9b4"  # 2a, 2b, 2c (public)

# 1. Firewall for the ALB: open port 80 to everyone.
ALB_SG=$("$AWS" ec2 create-security-group --group-name growfin-alb-sg --vpc-id $VPC \
  --description "Growfin ALB: HTTP from the internet" --query GroupId --output text)
"$AWS" ec2 authorize-security-group-ingress --group-id $ALB_SG --protocol tcp --port 80 --cidr 0.0.0.0/0 > /dev/null
# Let the ALB reach nginx on the server (port 9001).
"$AWS" ec2 authorize-security-group-ingress --group-id $SERVER_SG --protocol tcp --port 9001 --source-group $ALB_SG > /dev/null
echo "1. security group: $ALB_SG"

# 2. Target group: send traffic to port 9001 (nginx), and check /actuator/health every 15 seconds.
TG=$("$AWS" elbv2 create-target-group --name growfin-tg --protocol HTTP --port 9001 --vpc-id $VPC \
  --health-check-path /actuator/health --health-check-interval-seconds 15 \
  --healthy-threshold-count 2 --unhealthy-threshold-count 3 \
  --query "TargetGroups[0].TargetGroupArn" --output text)
"$AWS" elbv2 register-targets --target-group-arn $TG --targets Id=$INSTANCE
echo "2. target group: growfin-tg (server $INSTANCE on port 9001)"

# 3. The load balancer, open to the internet, spread over 3 zones.
ALB=$("$AWS" elbv2 create-load-balancer --name growfin-alb --type application --scheme internet-facing \
  --subnets $SUBNETS --security-groups $ALB_SG --query "LoadBalancers[0].LoadBalancerArn" --output text)
echo "3. load balancer: growfin-alb"

# 4. Listener: requests on port 80 go to the target group.
"$AWS" elbv2 create-listener --load-balancer-arn $ALB --protocol HTTP --port 80 \
  --default-actions Type=forward,TargetGroupArn=$TG > /dev/null
echo "4. listener: port 80 -> growfin-tg"

echo "Waiting for AWS to start the load balancer (2 to 4 minutes)..."
"$AWS" elbv2 wait load-balancer-available --load-balancer-arns $ALB
DNS=$("$AWS" elbv2 describe-load-balancers --load-balancer-arns $ALB --query "LoadBalancers[0].DNSName" --output text)
echo "Ready: http://$DNS/api/tasks"
