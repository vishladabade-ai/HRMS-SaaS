output "cluster_name" {
  value = module.eks.cluster_name
}

output "cluster_endpoint" {
  value = module.eks.cluster_endpoint
}

output "mysql_endpoint" {
  value = module.mysql.db_instance_endpoint
}

output "mysql_master_secret_arn" {
  value = module.mysql.db_instance_master_user_secret_arn
}

output "redis_endpoint" {
  value = aws_elasticache_replication_group.redis.primary_endpoint_address
}

output "files_bucket" {
  value = aws_s3_bucket.files.bucket
}
