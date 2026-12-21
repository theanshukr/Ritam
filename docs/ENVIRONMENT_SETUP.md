# RITAM — Environment Setup

## Required Environment Variables (`backend-java`)

| Variable | Default (Dev Only) | Description |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/vaanam_db` | PostgreSQL + PostGIS JDBC URL |
| `DATABASE_USER` | `vaanam_user` | PostgreSQL username |
| `DATABASE_PASSWORD` | `vaanam_password` | PostgreSQL password |
| `SECRET_KEY` | *(Required in prod)* | HS256 JWT signing secret (>= 32 bytes). Startup fails if missing unless `ALLOW_INSECURE_DEV_SECRET=true`. |
| `ALLOW_INSECURE_DEV_SECRET` | `false` | Set `true` only for local dev |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | `30` | JWT access token TTL |
| `REFRESH_TOKEN_EXPIRE_DAYS` | `7` | Refresh token TTL |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Allowed frontend origins |
| `MINIO_ENDPOINT` | `http://localhost:9000` | MinIO S3 endpoint |
| `MINIO_ACCESS_KEY` | `minioadmin` | MinIO access key |
| `MINIO_SECRET_KEY` | `minioadmin` | MinIO secret key |
| `MINIO_BUCKET` | `ritam-evidence` | MinIO bucket name |
| `SENTINEL_CLIENT_ID` | *(Required for Sentinel-2)* | Copernicus CDSE OAuth2 client ID |
| `SENTINEL_CLIENT_SECRET` | *(Required for Sentinel-2)* | Copernicus CDSE OAuth2 client secret |
| `NDVI_VEGETATION_LOSS_THRESHOLD` | `-0.15` | NDVI delta threshold for vegetation loss alerts |
| `NDVI_VEGETATION_GAIN_THRESHOLD` | `0.15` | NDVI delta threshold for vegetation gain |
