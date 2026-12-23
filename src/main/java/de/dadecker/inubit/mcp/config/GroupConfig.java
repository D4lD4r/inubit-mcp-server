package de.dadecker.inubit.mcp.config;

import de.dadecker.inubit.mcp.domain.model.E2ePolicy;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * One stage as written in the YAML. Its settings are inherited by all its servers. Names are not
 * validated here, so that {@link ConfigValidator} can report every problem at once.
 *
 * @param deploy feature 005: the group receives releases along the stage chain (group-level
 *               only; there is no {@code deploy} on a node)
 * @param credentials feature 010: the group's secret source and Parameter Store names
 * @param archives feature 015: {@code archives.productionOptIn} (group-level only, research R-15)
 * @param unsupported features 020, 021 and 024: the opt-ins for undocumented INUBIT interfaces,
 *                    {@code queueEntryRead}, {@code serverLogRead}, {@code nodeStatusRead},
 *                    {@code ioLogRead}, {@code nodeConfigRead} and {@code logLevelWrite}
 *                    (group-level only, see {@link UnsupportedConfig})
 * @param administration feature 022: the opt-ins for the administration areas (group-level only,
 *                       see {@link AdministrationConfig})
 */
public record GroupConfig(
    String name,
    boolean production,
    List<NodeConfig> nodes,
    WriteConfig write,
    TlsConfig tls,
    CliConfig cli,
    InventoryConfig inventory,
    Optional<VersionSetting> versionLine,
    Optional<Duration> timeout,
    Optional<Duration> cliTimeout,
    Optional<Duration> cliExportTimeout,
    Optional<Duration> hangingThreshold,
    Optional<Duration> confirmationTtl,
    DevelopmentConfig development,
    Optional<E2ePolicy> e2eTests,
    E2eConfig e2e,
    Optional<DeployConfig> deploy,
    CredentialsConfig credentials,
    ArchivesConfig archives,
    UnsupportedConfig unsupported,
    AdministrationConfig administration) {

    public GroupConfig {
        name = Optionals.orDefault(name, "");
        nodes = Optionals.copyOrEmpty(nodes);
        write = Optionals.orDefault(write, WriteConfig.EMPTY);
        tls = Optionals.orDefault(tls, TlsConfig.EMPTY);
        cli = Optionals.orDefault(cli, CliConfig.EMPTY);
        inventory = Optionals.orDefault(inventory, InventoryConfig.EMPTY);
        versionLine = Optionals.orEmpty(versionLine);
        timeout = Optionals.orEmpty(timeout);
        cliTimeout = Optionals.orEmpty(cliTimeout);
        cliExportTimeout = Optionals.orEmpty(cliExportTimeout);
        hangingThreshold = Optionals.orEmpty(hangingThreshold);
        confirmationTtl = Optionals.orEmpty(confirmationTtl);
        development = Optionals.orDefault(development, DevelopmentConfig.EMPTY);
        e2eTests = Optionals.orEmpty(e2eTests);
        e2e = Optionals.orDefault(e2e, E2eConfig.EMPTY);
        deploy = Optionals.orEmpty(deploy);
        credentials = Optionals.orDefault(credentials, CredentialsConfig.EMPTY);
        archives = Optionals.orDefault(archives, ArchivesConfig.EMPTY);
        unsupported = Optionals.orDefault(unsupported, UnsupportedConfig.EMPTY);
        administration = Optionals.orDefault(administration, Defaults.BUILTIN_ADMINISTRATION);
    }
}
