import { describe, expect, it } from "vitest";
import { optionalNumber, optionalText, problemToFormState, text } from "./forms";

function form(values: Record<string, string>) {
  const f = new FormData();
  for (const [k, v] of Object.entries(values)) f.set(k, v);
  return f;
}

describe("form field readers", () => {
  const f = form({ name: "  Synthetic Lodge  ", blank: "   ", rooms: "12", bad: "twelve" });

  it("trims text and treats missing fields as empty", () => {
    expect(text(f, "name")).toBe("Synthetic Lodge");
    expect(text(f, "missing")).toBe("");
  });

  it("maps blank optional text to undefined", () => {
    expect(optionalText(f, "blank")).toBeUndefined();
    expect(optionalText(f, "name")).toBe("Synthetic Lodge");
  });

  it("parses numbers and surfaces invalid input as NaN for server validation", () => {
    expect(optionalNumber(f, "rooms")).toBe(12);
    expect(optionalNumber(f, "blank")).toBeUndefined();
    expect(optionalNumber(f, "bad")).toBeNaN();
  });
});

describe("problemToFormState", () => {
  it("maps nested field paths onto input names and keeps the first message per field", () => {
    const state = problemToFormState({
      status: 422,
      detail: "Validation failed",
      correlationId: "corr-1",
      errors: [
        { field: "profile.name", message: "must not be blank" },
        { field: "profile.name", message: "second message" },
        { field: "tin", message: "invalid" },
      ],
    });
    expect(state).toEqual({
      status: "error",
      message: "Validation failed",
      correlationId: "corr-1",
      fieldErrors: { name: "must not be blank", tin: "invalid" },
    });
  });

  it("falls back to a generic message without field errors", () => {
    expect(problemToFormState({})).toEqual({
      status: "error",
      message: "The request could not be completed.",
      fieldErrors: undefined,
      correlationId: undefined,
    });
  });
});
