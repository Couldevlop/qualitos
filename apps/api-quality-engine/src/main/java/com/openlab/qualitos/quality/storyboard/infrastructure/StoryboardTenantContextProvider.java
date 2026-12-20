package com.openlab.qualitos.quality.storyboard.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.storyboard.application.TenantProvider;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("storyboardTenantContextProvider")
public class StoryboardTenantContextProvider implements TenantProvider {

    @Override
    public UUID requireTenantId() {
        if (!TenantContext.hasTenant()) throw new MissingTenantContextException();
        return UUID.fromString(TenantContext.getTenantId());
    }
}
