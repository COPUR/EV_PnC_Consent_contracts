package com.evpnc.consent.contracts;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

/**
 * CLI entry point to validate all OpenAPI 3.1.0, AsyncAPI 3.0.0, Draft 2020-12 JSON Schema,
 * and Apache Avro BACKWARD_TRANSITIVE contracts in {@code EV_PnC_Consent_contracts}.
 */
public final class ValidateContractsCli {

    private ValidateContractsCli() {
    }

    /**
     * Validates contracts under {@code --root <dir>} or the current working directory.
     *
     * @param args CLI flags
     */
    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        Path root = Path.of(".").toAbsolutePath().normalize();
        for (int i = 0; i < args.length - 1; i++) {
            if ("--root".equals(args[i])) {
                root = Path.of(args[i + 1]).toAbsolutePath().normalize();
            }
        }
        List<String> errors = new ContractValidator().validateAll(root);
        if (errors.isEmpty()) {
            out.println("OK: OpenAPI 3.1.0, AsyncAPI 3.0.0, JSON Schema 2020-12, and Avro checks passed.");
            return 0;
        }
        for (String error : errors) {
            err.println("ERROR: " + error);
        }
        return 1;
    }
}
