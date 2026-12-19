package io.github.cassiocintra.workspace_management.application.port.out;

import io.github.cassiocintra.workspace_management.domain.application.Application;

public interface ApplicationClients {

    String create(Application application);

    String renewSecret(Application application);

    void revoke(Application application);
}
