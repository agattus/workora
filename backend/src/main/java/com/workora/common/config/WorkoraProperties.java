package com.workora.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "workora")
public class WorkoraProperties {

    private final Jwt jwt = new Jwt();
    private final Bootstrap bootstrap = new Bootstrap();
    private final Invitations invitations = new Invitations();
    private final PasswordReset passwordReset = new PasswordReset();
    private final Cors cors = new Cors();
    private final Cookie cookie = new Cookie();
    private final Storage storage = new Storage();
    private final Mail mail = new Mail();
    private final RateLimit rateLimit = new RateLimit();
    private final Documents documents = new Documents();
    private String publicAppUrl = "http://localhost:5173";

    public Jwt getJwt() {
        return jwt;
    }

    public Bootstrap getBootstrap() {
        return bootstrap;
    }

    public Invitations getInvitations() {
        return invitations;
    }

    public PasswordReset getPasswordReset() {
        return passwordReset;
    }

    public Cors getCors() {
        return cors;
    }

    public Cookie getCookie() {
        return cookie;
    }

    public Storage getStorage() {
        return storage;
    }

    public Mail getMail() {
        return mail;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Documents getDocuments() {
        return documents;
    }

    public String getPublicAppUrl() {
        return publicAppUrl;
    }

    public void setPublicAppUrl(String publicAppUrl) {
        this.publicAppUrl = publicAppUrl;
    }

    public static class Jwt {
        private String secret;
        private int accessTokenMinutes = 15;
        private int refreshTokenDays = 14;
        private String issuer = "workora";

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public int getAccessTokenMinutes() {
            return accessTokenMinutes;
        }

        public void setAccessTokenMinutes(int accessTokenMinutes) {
            this.accessTokenMinutes = accessTokenMinutes;
        }

        public int getRefreshTokenDays() {
            return refreshTokenDays;
        }

        public void setRefreshTokenDays(int refreshTokenDays) {
            this.refreshTokenDays = refreshTokenDays;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }
    }

    public static class Bootstrap {
        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Invitations {
        private boolean exposeLink;
        private int ttlHours = 72;

        public boolean isExposeLink() {
            return exposeLink;
        }

        public void setExposeLink(boolean exposeLink) {
            this.exposeLink = exposeLink;
        }

        public int getTtlHours() {
            return ttlHours;
        }

        public void setTtlHours(int ttlHours) {
            this.ttlHours = ttlHours;
        }
    }

    public static class PasswordReset {
        private int ttlMinutes = 30;
        private boolean exposeLink;

        public int getTtlMinutes() {
            return ttlMinutes;
        }

        public void setTtlMinutes(int ttlMinutes) {
            this.ttlMinutes = ttlMinutes;
        }

        public boolean isExposeLink() {
            return exposeLink;
        }

        public void setExposeLink(boolean exposeLink) {
            this.exposeLink = exposeLink;
        }
    }

    public static class Cors {
        private String allowedOrigins = "http://localhost:5173";

        public String getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Cookie {
        private boolean secure;
        private String refreshName = "workora_refresh";

        public boolean isSecure() {
            return secure;
        }

        public void setSecure(boolean secure) {
            this.secure = secure;
        }

        public String getRefreshName() {
            return refreshName;
        }

        public void setRefreshName(String refreshName) {
            this.refreshName = refreshName;
        }
    }

    public static class Storage {
        private String provider = "local";
        private String localDir = "./var/storage";
        private final S3 s3 = new S3();

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getLocalDir() {
            return localDir;
        }

        public void setLocalDir(String localDir) {
            this.localDir = localDir;
        }

        public S3 getS3() {
            return s3;
        }

        public static class S3 {
            private String bucket;
            private String region = "us-east-1";
            private String endpoint;
            private String accessKey;
            private String secretKey;
            private boolean pathStyle = true;

            public String getBucket() {
                return bucket;
            }

            public void setBucket(String bucket) {
                this.bucket = bucket;
            }

            public String getRegion() {
                return region;
            }

            public void setRegion(String region) {
                this.region = region;
            }

            public String getEndpoint() {
                return endpoint;
            }

            public void setEndpoint(String endpoint) {
                this.endpoint = endpoint;
            }

            public String getAccessKey() {
                return accessKey;
            }

            public void setAccessKey(String accessKey) {
                this.accessKey = accessKey;
            }

            public String getSecretKey() {
                return secretKey;
            }

            public void setSecretKey(String secretKey) {
                this.secretKey = secretKey;
            }

            public boolean isPathStyle() {
                return pathStyle;
            }

            public void setPathStyle(boolean pathStyle) {
                this.pathStyle = pathStyle;
            }
        }
    }

    public static class Mail {
        private String provider = "outbox";
        private String outboxDir = "./var/mail-outbox";
        private final Smtp smtp = new Smtp();

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getOutboxDir() {
            return outboxDir;
        }

        public void setOutboxDir(String outboxDir) {
            this.outboxDir = outboxDir;
        }

        public Smtp getSmtp() {
            return smtp;
        }

        public static class Smtp {
            private String host;
            private int port = 587;
            private String username;
            private String password;
            private String from;
            private boolean starttls = true;

            public String getHost() {
                return host;
            }

            public void setHost(String host) {
                this.host = host;
            }

            public int getPort() {
                return port;
            }

            public void setPort(int port) {
                this.port = port;
            }

            public String getUsername() {
                return username;
            }

            public void setUsername(String username) {
                this.username = username;
            }

            public String getPassword() {
                return password;
            }

            public void setPassword(String password) {
                this.password = password;
            }

            public String getFrom() {
                return from;
            }

            public void setFrom(String from) {
                this.from = from;
            }

            public boolean isStarttls() {
                return starttls;
            }

            public void setStarttls(boolean starttls) {
                this.starttls = starttls;
            }
        }
    }

    public static class RateLimit {
        private int authRequestsPerMinute = 20;
        private int documentUploadsPerMinute = 20;

        public int getAuthRequestsPerMinute() {
            return authRequestsPerMinute;
        }

        public void setAuthRequestsPerMinute(int authRequestsPerMinute) {
            this.authRequestsPerMinute = authRequestsPerMinute;
        }

        public int getDocumentUploadsPerMinute() {
            return documentUploadsPerMinute;
        }

        public void setDocumentUploadsPerMinute(int documentUploadsPerMinute) {
            this.documentUploadsPerMinute = documentUploadsPerMinute;
        }
    }

    public static class Documents {
        private long maxBytes = 25L * 1024 * 1024;
        private int maxZipEntries = 1024;
        private long maxZipUncompressedBytes = 80L * 1024 * 1024;
        private int maxConcurrentPerMembership = 3;
        private int maxConcurrentJvm = 2;
        private int staleUploadMinutes = 10;
        private String allowedExtensions = "pdf,xlsx,xls,docx,doc,jpg,jpeg,png";

        public long getMaxBytes() {
            return maxBytes;
        }

        public void setMaxBytes(long maxBytes) {
            this.maxBytes = maxBytes;
        }

        public int getMaxZipEntries() {
            return maxZipEntries;
        }

        public void setMaxZipEntries(int maxZipEntries) {
            this.maxZipEntries = maxZipEntries;
        }

        public long getMaxZipUncompressedBytes() {
            return maxZipUncompressedBytes;
        }

        public void setMaxZipUncompressedBytes(long maxZipUncompressedBytes) {
            this.maxZipUncompressedBytes = maxZipUncompressedBytes;
        }

        public int getMaxConcurrentPerMembership() {
            return maxConcurrentPerMembership;
        }

        public void setMaxConcurrentPerMembership(int maxConcurrentPerMembership) {
            this.maxConcurrentPerMembership = maxConcurrentPerMembership;
        }

        public int getMaxConcurrentJvm() {
            return maxConcurrentJvm;
        }

        public void setMaxConcurrentJvm(int maxConcurrentJvm) {
            this.maxConcurrentJvm = maxConcurrentJvm;
        }

        public int getStaleUploadMinutes() {
            return staleUploadMinutes;
        }

        public void setStaleUploadMinutes(int staleUploadMinutes) {
            this.staleUploadMinutes = staleUploadMinutes;
        }

        public String getAllowedExtensions() {
            return allowedExtensions;
        }

        public void setAllowedExtensions(String allowedExtensions) {
            this.allowedExtensions = allowedExtensions;
        }
    }
}
