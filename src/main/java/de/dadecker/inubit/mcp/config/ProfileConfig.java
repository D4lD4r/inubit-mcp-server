package de.dadecker.inubit.mcp.config;

import de.dadecker.inubit.mcp.domain.model.GroupId;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ProfileInfo;
import de.dadecker.inubit.mcp.domain.model.StageChain;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * The whole YAML configuration of one profile (data-model.md → ProfileConfig; 002
 * contracts/configuration.md, format v2).
 *
 * @param workspace the artifact workspace of feature 003 (contracts/configuration-delta.md);
 *                  {@link ConfigLoader} sets the default {@code ~/.inubit-mcp/<profile>/workspace},
 *                  {@link ConfigValidator} checks it and creates it if missing
 * @param updateCheck the check for a newer release of this server (feature 016)
 * @param knowledge the local knowledge of feature 019; {@link ConfigLoader} fills its defaults
 * @param uploads the local files the server may send to INUBIT (feature 022)
 */
public record ProfileConfig(
    ProfileSection profile,
    TerminologyConfig terminology,
    CredentialsConfig credentials,
    List<GroupConfig> groups,
    Defaults defaults,
    Path auditDirectory,
    LogLevel logLevel,
    ResultLimits resultLimits,
    Path workspace,
    UpdateCheckConfig updateCheck,
    KnowledgeConfig knowledge,
    UploadsConfig uploads) {

    public ProfileConfig {
        profile = Optionals.orDefault(profile, ProfileSection.EMPTY);
        terminology = Optionals.orDefault(terminology, TerminologyConfig.EMPTY);
        credentials = Optionals.orDefault(credentials, CredentialsConfig.EMPTY);
        groups = Optionals.copyOrEmpty(groups);
        defaults = Optionals.orDefault(defaults, Defaults.EMPTY);
        Objects.requireNonNull(auditDirectory, "auditDirectory");
        logLevel = Optionals.orDefault(logLevel, LogLevel.INFO);
        resultLimits = Optionals.orDefault(resultLimits, ResultLimits.DEFAULT);
        Objects.requireNonNull(workspace, "workspace");
        updateCheck = Optionals.orDefault(updateCheck, UpdateCheckConfig.DEFAULT);
        Objects.requireNonNull(knowledge, "knowledge");
        uploads = Optionals.orDefault(uploads, UploadsConfig.EMPTY);
    }

    /**
     * The profile with its effective terminology and credential prefix.
     *
     * @throws IllegalArgumentException if the profile, terminology or credentials section is
     *     invalid; call this only after {@link ConfigValidator} reported no errors
     */
    public ProfileInfo profileInfo() {
        return new ProfileInfo(profile.name(), profile.description(), terminology.effective(),
            credentialPrefix());
    }

    /**
     * The effective prefix of the credential entry names (002 research D-6, feature 011 R-6):
     * {@code credentials.prefix}, else {@code credentials.envPrefix}, else {@code INUBIT_} plus the
     * normalized profile name. Not
     * validated, so that the configuration check can name the variables even of a file with
     * errors; {@link ConfigValidator} reports an invalid prefix or profile name.
     */
    public String credentialPrefix() {
        return credentials.profilePrefix()
            .orElseGet(() -> ProfileInfo.defaultCredentialPrefix(profile.name()));
    }

    /**
     * Every credential store entry name this profile derives: per node, the node-specific and the
     * group-wide name of each kind (002 US2 review P1), under the prefix of the node's
     * {@link SecretPlan}. Only nodes whose effective source is the credential store derive names
     * (feature 010 research R-13, feature 011 R-6); a profile whose nodes are all AWS derives none.
     */
    public Set<String> credentialEntryNames() {
        Set<String> names = new TreeSet<>();
        for (SecretPlan plan : secretPlans().values()) {
            if (plan.entries().isEmpty()) {
                continue;
            }
            CredentialNames variables = plan.entries().get();
            for (String kind : CredentialNames.KINDS) {
                names.addAll(variables.candidates(kind));
            }
            // feature 004 (review m-g): the optional e2e basic authentication
            for (String kind : CredentialNames.E2E_KINDS) {
                names.addAll(variables.candidates(kind));
            }
        }
        return names;
    }

    /**
     * Every name an earlier version read as a credential variable for this profile (feature 011,
     * FR-003): every kind (including the trust store password and the end-to-end kinds) of every
     * node, also of AWS nodes, node-specific and group-wide, under the prefix the node uses (or
     * would use) as a credential store node — its own source's {@code prefix}, else
     * {@link #credentialPrefix()}.
     */
    public Set<String> credentialNameSet() {
        Set<String> names = new TreeSet<>();
        for (SecretPlan plan : secretPlans().values()) {
            CredentialNames entries = plan.entries()
                .orElseGet(() -> new CredentialNames(credentialPrefix(), plan.node()));
            for (String kind : CredentialNames.KINDS) {
                names.addAll(entries.candidates(kind));
            }
            for (String kind : CredentialNames.E2E_KINDS) {
                names.addAll(entries.candidates(kind));
            }
        }
        return names;
    }

    /**
     * The fully resolved settings of every server, in config order.
     *
     * @throws IllegalArgumentException if a stage or server name is invalid or a base URL is
     *     missing; call this only after {@link ConfigValidator} reported no errors
     */
    public List<EffectiveNodeConfig> effectiveNodes() {
        return nodes(true);
    }

    /**
     * The resolved settings of every server whose stage and server names are valid and whose
     * {@code baseUrl} is set, in config order. {@link ConfigValidator} reports the others.
     */
    public List<EffectiveNodeConfig> resolvableNodes() {
        return nodes(false);
    }

    /**
     * The stage chain of feature 005 (research D-2) from the {@code deploy} records of the
     * groups, in config order.
     *
     * @throws IllegalArgumentException if a group name, a {@code deploy.from} or an exclusion
     *     is invalid or the chain has a cycle; call this only after {@link ConfigValidator}
     *     reported no errors
     */
    public StageChain stageChain() {
        Set<String> names = new TreeSet<>();
        groups.forEach(group -> names.add(group.name()));
        Map<GroupId, StageChain.ChainLink> targets = new LinkedHashMap<>();
        for (GroupConfig group : groups) {
            if (group.deploy().isEmpty()) {
                continue;
            }
            DeployConfig deploy = group.deploy().get();
            String from = deploy.from().strip();
            if (!names.contains(from) || from.equals(group.name())) {
                // the same rule as ConfigValidator.checkChain (stage 1 review #6)
                throw new IllegalArgumentException("deploy.from of " + group.name()
                    + " does not name another existing group");
            }
            targets.put(new GroupId(group.name()), new StageChain.ChainLink(new GroupId(from),
                deploy.mode(), deploy.exclude().stream().map(ProfileConfig::exclusion).toList()));
        }
        return new StageChain(targets);
    }

    private static StageChain.Exclusion exclusion(ExcludeRule rule) {
        List<StageChain.Exclusion> set = new ArrayList<>();
        rule.diagramGroup().ifPresent(value -> set.add(new StageChain.Exclusion(
            StageChain.Exclusion.Kind.DIAGRAM_GROUP, value.strip())));
        rule.name().ifPresent(value -> set.add(new StageChain.Exclusion(
            StageChain.Exclusion.Kind.NAME, value.strip())));
        rule.repositoryPath().ifPresent(value -> set.add(new StageChain.Exclusion(
            StageChain.Exclusion.Kind.REPOSITORY_PATH, value.strip())));
        if (set.size() != 1) {
            throw new IllegalArgumentException("An exclude entry needs exactly one key");
        }
        return set.get(0);
    }

    /** Ids of all servers with valid stage and server names (with or without base URL). */
    public List<NodeId> nodeIds() {
        List<NodeId> ids = new ArrayList<>();
        for (GroupConfig group : groups) {
            for (NodeConfig node : group.nodes()) {
                if (GroupId.isValidName(group.name()) && GroupId.isValidName(node.name())) {
                    ids.add(NodeId.of(group.name(), node.name()));
                }
            }
        }
        return List.copyOf(ids);
    }

    /**
     * The secret plan of every server with valid stage and server names (feature 010, research
     * R-6), in config order.
     */
    public Map<NodeId, SecretPlan> secretPlans() {
        Map<NodeId, SecretPlan> plans = new LinkedHashMap<>();
        for (GroupConfig group : groups) {
            for (NodeConfig node : group.nodes()) {
                if (GroupId.isValidName(group.name()) && GroupId.isValidName(node.name())) {
                    SecretPlan plan = secretPlan(group, node);
                    plans.put(plan.node(), plan);
                }
            }
        }
        return Collections.unmodifiableMap(plans);
    }

    private SecretPlan secretPlan(GroupConfig group, NodeConfig node) {
        return SecretPlan.resolve(credentials, credentialPrefix(), group, node);
    }

    private List<EffectiveNodeConfig> nodes(boolean strict) {
        List<EffectiveNodeConfig> result = new ArrayList<>();
        for (GroupConfig group : groups) {
            for (NodeConfig node : group.nodes()) {
                boolean resolvable = GroupId.isValidName(group.name())
                    && GroupId.isValidName(node.name()) && node.baseUrl().isPresent();
                if (strict || resolvable) {
                    result.add(EffectiveNodeConfig.resolve(defaults, group, node,
                        credentialPrefix(), secretPlan(group, node)));
                }
            }
        }
        return List.copyOf(result);
    }
}
