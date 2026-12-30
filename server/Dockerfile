# Minimal runtime image for the Nura Baby auth server.
# Build: docker build -t nura-baby-server:latest .
# Run:   docker run -d --name nura-baby-server --env-file .env -p 127.0.0.1:19080:8080 nura-baby-server:latest
FROM node:22-alpine

WORKDIR /app

# Install production dependencies first so this layer is cached across code changes.
COPY package.json package-lock.json ./
RUN npm ci --omit=dev

COPY src ./src

ENV NODE_ENV=production
EXPOSE 8080

# The server reads configuration from environment variables (see .env.example).
CMD ["node", "src/server.js"]
