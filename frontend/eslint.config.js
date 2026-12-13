import js from "@eslint/js";
import reactHooks from "eslint-plugin-react-hooks";
import reactRefresh from "eslint-plugin-react-refresh";
import globals from "globals";
import tseslint from "typescript-eslint";

// Features talk to each other through their index.ts only.
const featureInternals = { group: ["@/features/*/*"], message: "Import a feature through its index.ts." };
const upperLayers = {
  group: ["@/app/*", "@/pages/*"],
  message: "Lower layers (features, shared) must not import from app/ or pages/.",
};

export default tseslint.config(
  { ignores: ["dist", "playwright-report", "test-results", "src/shared/api/schema", "src/shared/ui"] },
  {
    files: ["**/*.{ts,tsx}"],
    extends: [js.configs.recommended, ...tseslint.configs.recommended, reactHooks.configs.flat.recommended],
    languageOptions: { ecmaVersion: 2022, globals: globals.browser },
    plugins: { "react-refresh": reactRefresh },
    rules: {
      "react-refresh/only-export-components": ["warn", { allowConstantExport: true }],
      "no-restricted-imports": ["error", { patterns: [featureInternals] }],
    },
  },
  // features/ and shared/ never import app/ or pages/; shared/ never imports a feature.
  {
    files: ["src/features/**/*.{ts,tsx}"],
    rules: { "no-restricted-imports": ["error", { patterns: [featureInternals, upperLayers] }] },
  },
  {
    files: ["src/shared/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        {
          patterns: [
            upperLayers,
            { group: ["@/features/*"], message: "shared/ must not depend on a feature; move the code to shared/." },
          ],
        },
      ],
    },
  },
);
