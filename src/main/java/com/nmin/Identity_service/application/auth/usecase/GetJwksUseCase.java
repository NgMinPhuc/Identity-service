package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** Public: other services fetch the signing keys here and verify access tokens locally. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GetJwksUseCase {

    TokenGateway tokenGateway;

    public String execute() {
        return tokenGateway.publicJwksJson();
    }
}
