/** Choice settings used in the legal texts – shared by the admin form and the public pages. */

export type ChoiceOptions = readonly (readonly [string, string])[];

export const VAT_PAYER_OPTIONS: ChoiceOptions = [
  ["yes", "je plátcem DPH"],
  ["no", "není plátcem DPH"],
];

export const CONTRACT_FORMATION_OPTIONS: ChoiceOptions = [
  ["on_receipt", "okamžikem doručení objednávky prodávajícímu"],
  ["on_confirmation", "potvrzením objednávky prodávajícím"],
];

/** Text of the chosen option, or "" when nothing is chosen yet. */
export function choiceText(options: ChoiceOptions, value: string | null | undefined): string {
  return options.find(([key]) => key === value)?.[1] ?? "";
}
