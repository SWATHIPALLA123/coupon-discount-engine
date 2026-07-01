# Coupon & Discount Engine

## Overview
Coupon & Discount Engine is a Spring Boot backend application that applies coupons and discounts during order checkout. It supports multiple coupon types, validates coupon eligibility, prevents invalid coupon usage, and calculates the final payable amount.

## Features

- Apply single and multiple coupons
- Flat Discount
- Percentage Discount
- Conditional Discount
- Coupon Eligibility Validation
- Prevent Duplicate Coupon Usage
- Transaction Management using @Transactional
- Strategy Pattern for Discount Calculation
- Hibernate Validator
- Spring Data JPA
- MySQL Database
- Swagger API Documentation
- Postman Collection

## Tech Stack

- Java 17
- Spring Boot 3.3.0
- Spring Data JPA
- Hibernate
- MySQL
- Maven
- Swagger (OpenAPI)
- Postman

## Project Structure

controller

service

repository

model

dto

strategy

validator

exception

config

init

## Database Tables

- coupons
- orders
- user_coupons
- order_discounts

## API

### Checkout API

POST

```
http://localhost:8081/api/checkout
```

### Sample Request

```json
{
  "userId": 1,
  "couponCodes": [
    "WELCOME10",
    "SUMMER20"
  ],
  "originalAmount": 2500,
  "category": "Electronics"
}
```

### Sample Response

```json
{
  "orderId": 1,
  "originalAmount": 2500,
  "totalDiscount": 508.00,
  "finalAmount": 1992.00,
  "appliedDiscounts": [
    {
      "couponCode": "WELCOME10",
      "discountAmount": 10.00
    },
    {
      "couponCode": "SUMMER20",
      "discountAmount": 498.00
    }
  ]
}
```

## Swagger

```
http://localhost:8081/swagger-ui/index.html
```

## Author

Swathi Palla
