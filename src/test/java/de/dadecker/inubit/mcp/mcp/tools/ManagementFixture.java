package de.dadecker.inubit.mcp.mcp.tools;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;

/**
 * The fake server of the management check (feature 026, tasks.md T002, T010, quickstart
 * "Validation scenarios"): the owner's diagram list holds the system diagram {@code SD-HTTP} and
 * the technical workflow {@code TW-Out}; {@code SD-HTTP} has the {@code sdExtSystem} elements
 * {@code Central-Backend} (node 201, links {@code Demo-HTTP-Out-A} and {@code -B}) and
 * {@code Second-Backend} (node 202, links {@code -B}, {@code -C} and {@code Demo-HTTP-Gone});
 * {@code TW-Out} uses {@code Demo-HTTP-Out-A} as node 301. The module list is the StartCLI export
 * {@code export_modules_management.zip} ({@code -A} … {@code -D}, {@code -C} twice).
 */
public final class ManagementFixture {

    private static final String MODEL = "/ibis/rest/model/";

    private ManagementFixture() {
    }

    /** Stubs the REST answers of the T002 fixtures on {@code server}. */
    public static void stub(WireMockServer server) {
        server.stubFor(get(urlPathEqualTo("/ibis/rest/system/info"))
            .willReturn(RestFixtures.response("system_info", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "models"))
            .willReturn(RestFixtures.response("model-models-management", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "modelByName/SD-HTTP"))
            .willReturn(RestFixtures.response("model-by-name-systemdiagram", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "modelByName/TW-Out"))
            .willReturn(RestFixtures.response("model-by-name-tw-out", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/SD-HTTP/201"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-central-backend", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/SD-HTTP/202"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-sd-ext-system-2", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/TW-Out/301"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-managed-module", "xml")));
    }

    /** StartCLI exporting {@code export_modules_management.zip} as the module list. */
    public static FakeProcessLauncher startCli() {
        return InventoryToolFixture.exportingStartCli("export_modules_management.zip");
    }
}
