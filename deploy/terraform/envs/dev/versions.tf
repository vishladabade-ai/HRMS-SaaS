terraform {
  required_version = ">= 1.6"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.100"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }

  # Remote state. Create the bucket + DynamoDB table once (manually or via a bootstrap stack),
  # then uncomment and run `terraform init -migrate-state`.
  # backend "s3" {
  #   bucket         = "hrms-terraform-state"
  #   key            = "envs/dev/terraform.tfstate"
  #   region         = "ap-south-1"
  #   dynamodb_table = "hrms-terraform-locks"
  #   encrypt        = true
  # }
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project     = "hrms"
      Environment = var.environment
      ManagedBy   = "terraform"
    }
  }
}
