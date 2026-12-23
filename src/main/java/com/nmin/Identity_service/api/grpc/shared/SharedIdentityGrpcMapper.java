package com.nmin.Identity_service.api.grpc.shared;

import com.google.protobuf.Timestamp;
import com.ngminphuc.interview.proto.common.PageResponse;
import com.ngminphuc.interview.proto.common.Role;
import com.ngminphuc.interview.proto.identity.Jwk;
import com.ngminphuc.interview.proto.identity.ListUsersRequest;
import com.ngminphuc.interview.proto.identity.ListUsersResponse;
import com.ngminphuc.interview.proto.identity.TokenPair;
import com.ngminphuc.interview.proto.identity.User;
import com.ngminphuc.interview.proto.identity.UserStatus;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.result.UserSummary;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Maps between the shared {@code identity.IdentityService} protobuf contract and
 * Identity-service's internal application commands, results, and domain objects.
 */
@Component
public class SharedIdentityGrpcMapper {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 100;
    static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);
    private static final String PAGE_TOKEN_PREFIX = "v2:";

    public User toUser(com.nmin.Identity_service.domain.user.User user, Collection<String> roleNames) {
        User.Builder builder = User.newBuilder()
                .setUserId(user.getUserId().toString())
                .setEmail(nullToEmpty(user.getEmail()))
                .setDisplayName(nullToEmpty(user.getFullName()))
                .setRole(mapPrimaryRole(roleNames, user.getRole()))
                .setStatus(user.getDeletedAt() != null ? UserStatus.USER_STATUS_DELETED : mapStatus(user.getStatus()));
        if (user.getCreatedAt() != null) {
            builder.setCreatedAt(toTimestamp(user.getCreatedAt()));
        }
        if (user.getUpdatedAt() != null) {
            builder.setUpdatedAt(toTimestamp(user.getUpdatedAt()));
        }
        return builder.build();
    }

    public User toUser(UserSummary summary) {
        User.Builder builder = User.newBuilder()
                .setUserId(summary.userId() != null ? summary.userId().toString() : "")
                .setEmail(nullToEmpty(summary.email()))
                .setDisplayName(nullToEmpty(summary.fullName()))
                .setRole(mapPrimaryRole(summary.roles(), null))
                .setStatus(mapStatus(summary.status()));
        if (summary.createdAt() != null) {
            builder.setCreatedAt(toTimestamp(summary.createdAt()));
        }
        return builder.build();
    }

    public TokenPair toTokenPair(String accessToken, String refreshToken, long accessTtlSeconds, String tokenType) {
        Instant now = Instant.now();
        return TokenPair.newBuilder()
                .setAccessToken(nullToEmpty(accessToken))
                .setRefreshToken(nullToEmpty(refreshToken))
                .setAccessExpiresAt(toTimestamp(now.plusSeconds(accessTtlSeconds > 0 ? accessTtlSeconds : TokenGateway.ACCESS_TOKEN_TTL_SECONDS)))
                .setRefreshExpiresAt(toTimestamp(now.plus(REFRESH_TOKEN_TTL)))
                .setTokenType(tokenType != null && !tokenType.isBlank() ? tokenType : "Bearer")
                .build();
    }

    public ListUsersCommand toListUsersCommand(ListUsersRequest request) {
        int pageSize = request.hasPage() && request.getPage().getPageSize() > 0
                ? Math.min(request.getPage().getPageSize(), MAX_PAGE_SIZE)
                : DEFAULT_PAGE_SIZE;
        long offset = decodeOffset(request.hasPage() ? request.getPage().getPageToken() : "");

        String statusFilter = request.hasStatusFilter() && request.getStatusFilter() != UserStatus.USER_STATUS_UNSPECIFIED
                ? mapStatusToDomain(request.getStatusFilter())
                : null;
        String roleFilter = request.hasRoleFilter() && request.getRoleFilter() != Role.ROLE_UNSPECIFIED
                ? mapRoleToDomain(request.getRoleFilter())
                : null;
        String query = request.hasQuery() && !request.getQuery().isBlank()
                ? request.getQuery().trim()
                : null;

        return ListUsersCommand.byOffset(offset, pageSize, statusFilter, roleFilter, query);
    }

    public ListUsersResponse toListUsersResponse(ListUsersResult result, int page, int pageSize) {
        return toListUsersResponse(result, (long) page * pageSize);
    }

    public ListUsersResponse toListUsersResponse(ListUsersResult result, long offset) {
        List<User> users = result.users().stream().map(this::toUser).toList();
        String nextToken = (offset + users.size()) < result.totalCount()
                ? encodeOffset(offset + users.size())
                : "";

        return ListUsersResponse.newBuilder()
                .addAllUsers(users)
                .setPage(PageResponse.newBuilder()
                        .setNextPageToken(nextToken)
                        .setTotalSize((int) Math.min(Integer.MAX_VALUE, result.totalCount()))
                        .build())
                .build();
    }

    public String mapRoleToDomain(Role role) {
        return switch (role) {
            case ROLE_ADMIN -> "ADMIN";
            case ROLE_SERVICE -> "SERVICE";
            case ROLE_CANDIDATE -> "USER";
            default -> throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "role is required");
        };
    }

    public Role mapPrimaryRole(Collection<String> roles, String fallbackRole) {
        if (roles != null && !roles.isEmpty()) {
            if (roles.contains("ADMIN")) {
                return Role.ROLE_ADMIN;
            }
            if (roles.contains("SERVICE")) {
                return Role.ROLE_SERVICE;
            }
            if (roles.contains("USER") || roles.contains("CANDIDATE")) {
                return Role.ROLE_CANDIDATE;
            }
        }
        if (fallbackRole != null) {
            return switch (fallbackRole) {
                case "ADMIN" -> Role.ROLE_ADMIN;
                case "SERVICE" -> Role.ROLE_SERVICE;
                case "USER", "CANDIDATE" -> Role.ROLE_CANDIDATE;
                default -> Role.ROLE_UNSPECIFIED;
            };
        }
        return Role.ROLE_UNSPECIFIED;
    }

    public UserStatus mapStatus(String status) {
        if (status == null) {
            return UserStatus.USER_STATUS_UNSPECIFIED;
        }
        return switch (status) {
            case "ACTIVE" -> UserStatus.USER_STATUS_ACTIVE;
            case "INACTIVE", "BANNED" -> UserStatus.USER_STATUS_DISABLED;
            case "DELETED" -> UserStatus.USER_STATUS_DELETED;
            default -> UserStatus.USER_STATUS_UNSPECIFIED;
        };
    }

    public String mapStatusToDomain(UserStatus status) {
        return switch (status) {
            case USER_STATUS_ACTIVE -> "ACTIVE";
            case USER_STATUS_DISABLED -> "INACTIVE";
            default -> throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "Unsupported status_filter");
        };
    }

    public List<Jwk> parseJwks(String jwksJson) {
        try {
            JWKSet set = JWKSet.parse(jwksJson);
            return set.getKeys().stream()
                    .filter(RSAKey.class::isInstance)
                    .map(RSAKey.class::cast)
                    .map(rsa -> Jwk.newBuilder()
                            .setKty(rsa.getKeyType() != null ? rsa.getKeyType().getValue() : "RSA")
                            .setKid(nullToEmpty(rsa.getKeyID()))
                            .setUse(rsa.getKeyUse() != null ? rsa.getKeyUse().identifier() : "sig")
                            .setAlg(rsa.getAlgorithm() != null ? rsa.getAlgorithm().getName() : "RS256")
                            .setN(rsa.getModulus() != null ? rsa.getModulus().toString() : "")
                            .setE(rsa.getPublicExponent() != null ? rsa.getPublicExponent().toString() : "")
                            .build())
                    .toList();
        } catch (ParseException e) {
            throw new IllegalStateException("Failed to parse public JWKS JSON", e);
        }
    }

    public UUID requireUuid(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, field + " is required");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, field + " must be a valid UUID");
        }
    }

    public Timestamp toTimestamp(LocalDateTime ldt) {
        return toTimestamp(ldt.atOffset(ZoneOffset.UTC).toInstant());
    }

    public Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }

    private long decodeOffset(String token) {
        if (token == null || token.isBlank()) {
            return 0L;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(token.trim()), StandardCharsets.UTF_8);
            if (!decoded.startsWith(PAGE_TOKEN_PREFIX)) {
                throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "Invalid page_token");
            }
            long offset = Long.parseLong(decoded.substring(PAGE_TOKEN_PREFIX.length()));
            if (offset < 0) {
                throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "Invalid page_token");
            }
            return offset;
        } catch (IllegalArgumentException e) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "Invalid page_token");
        }
    }

    private String encodeOffset(long offset) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((PAGE_TOKEN_PREFIX + offset).getBytes(StandardCharsets.UTF_8));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
