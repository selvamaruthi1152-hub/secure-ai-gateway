package com.securegateway.provider;

import com.securegateway.GatewayRequest;

public interface AiProviderClient {

    GatewayResponse complete(GatewayRequest request);

}
