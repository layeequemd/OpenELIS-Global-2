import React from "react";
import { render, screen } from "@testing-library/react";
import { renderHook, act } from "@testing-library/react-hooks";
import { waitFor } from "@testing-library/dom";
import userEvent from "@testing-library/user-event";
import { IntlProvider } from "react-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import messages from "../../languages/en.json";
import { getFromOpenElisServer } from "../utils/Utils";
import OrderResultReporting from "./OrderResultReporting";
import useResultReporting from "./useResultReporting";

vi.mock("../utils/Utils", async () => {
  const actual = await vi.importActual("../utils/Utils");
  return { ...actual, getFromOpenElisServer: vi.fn() };
});

// ---------------------------------------------------------------------------
// Result reporting on the order form: which tests tell the patient and/or the
// requester by email or SMS when a result is validated.
//
// Faults this replaces:
//  - every order was saved with its own notification config (all boxes
//    unticked), so the defaults an admin set per test never applied;
//  - unticking a box did nothing (a number was compared with a string id);
//  - with two samples, each sample's component replaced the other's ticks.
// ---------------------------------------------------------------------------

const CBC = { id: "1", name: "CBC" };
const ESR = { id: "2", name: "ESR" };

/** What GET /rest/TestNotificationConfig/raw/list answers for one test. */
const config = (testId, active) => {
  const option = (method, person) => ({
    notificationNature: "RESULT_VALIDATION",
    notificationMethod: method,
    notificationPersonType: person,
    active: active.includes(`${method}_${person}`),
  });
  // The server answers with one named property per option (checked against
  // the real endpoint), not a list.
  return {
    testId,
    patientEmail: option("EMAIL", "PATIENT"),
    patientSMS: option("SMS", "PATIENT"),
    providerEmail: option("EMAIL", "PROVIDER"),
    providerSMS: option("SMS", "PROVIDER"),
    patientWhatsApp: option("WHATSAPP", "PATIENT"),
    providerWhatsApp: option("WHATSAPP", "PROVIDER"),
  };
};

const serverAnswers = (configs) =>
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback(configs),
  );

/** The order values after the hook last reported, starting from `before`. */
const lastReported = (setOrderFormValues, before = {}) =>
  setOrderFormValues.mock.calls.at(-1)[0](before);

describe("useResultReporting", () => {
  let setOrderFormValues;

  beforeEach(() => {
    getFromOpenElisServer.mockReset();
    setOrderFormValues = vi.fn();
  });

  const renderReporting = (samples) =>
    renderHook(() => useResultReporting(samples, setOrderFormValues));

  it("starts with the boxes ticked that the tests are set to report by default", async () => {
    serverAnswers([
      config("1", ["EMAIL_PATIENT", "EMAIL_PROVIDER", "WHATSAPP_PROVIDER"]),
      config("2", ["SMS_PATIENT", "WHATSAPP_PATIENT"]),
    ]);

    const { result } = renderReporting([{ tests: [CBC, ESR] }]);

    await waitFor(() =>
      expect(result.current.selection.patientEmail).toEqual(["1"]),
    );
    expect(result.current.selection).toEqual({
      patientEmail: ["1"],
      patientSMS: ["2"],
      providerEmail: ["1"],
      providerSMS: [],
      patientWhatsApp: ["2"],
      providerWhatsApp: ["1"],
    });
    expect(getFromOpenElisServer.mock.calls[0][0]).toBe(
      "/rest/TestNotificationConfig/raw/list?testIds=1&testIds=2",
    );
  });

  it("saves the order with its own notification config once the defaults are in", async () => {
    serverAnswers([config("1", ["EMAIL_PATIENT"])]);

    renderReporting([{ tests: [CBC] }]);

    await waitFor(() => expect(setOrderFormValues).toHaveBeenCalled());
    expect(lastReported(setOrderFormValues, { labNo: "A1" })).toEqual({
      labNo: "A1",
      customNotificationLogic: true,
      patientEmailNotificationTestIds: ["1"],
      patientSMSNotificationTestIds: [],
      providerEmailNotificationTestIds: [],
      providerSMSNotificationTestIds: [],
      patientWhatsAppNotificationTestIds: [],
      providerWhatsAppNotificationTestIds: [],
    });
  });

  it("leaves the order on the tests' own defaults until the defaults are known or a box is changed", async () => {
    // The answer never arrives.
    getFromOpenElisServer.mockImplementation(() => {});

    renderReporting([{ tests: [CBC] }]);

    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(setOrderFormValues).not.toHaveBeenCalled();
  });

  it("does not take a failed read for 'nothing is reported'", async () => {
    getFromOpenElisServer.mockImplementation((url, callback) =>
      callback(undefined),
    );

    renderReporting([{ tests: [CBC] }]);

    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(setOrderFormValues).not.toHaveBeenCalled();
  });

  it("ticks and unticks a test", async () => {
    serverAnswers([]);
    const { result } = renderReporting([{ tests: [CBC] }]);

    act(() => result.current.toggle("patientEmail", "1", true));
    expect(result.current.selection.patientEmail).toEqual(["1"]);
    expect(lastReported(setOrderFormValues).customNotificationLogic).toBe(true);

    act(() => result.current.toggle("patientEmail", "1", false));
    expect(result.current.selection.patientEmail).toEqual([]);
    expect(
      lastReported(setOrderFormValues).patientEmailNotificationTestIds,
    ).toEqual([]);
  });

  it("keeps the ticks of every test and sample", async () => {
    serverAnswers([]);
    const { result } = renderReporting([{ tests: [CBC] }, { tests: [ESR] }]);

    act(() => result.current.toggle("providerEmail", "1", true));
    act(() => result.current.toggle("providerEmail", "2", true));
    act(() => result.current.toggle("patientSMS", "2", true));

    expect(
      lastReported(setOrderFormValues).providerEmailNotificationTestIds,
    ).toEqual(["1", "2"]);
    expect(
      lastReported(setOrderFormValues).patientSMSNotificationTestIds,
    ).toEqual(["2"]);
  });

  it("ticks and unticks WhatsApp for the patient and the requester separately", async () => {
    serverAnswers([]);
    const { result } = renderReporting([{ tests: [CBC] }]);

    act(() => result.current.toggle("patientWhatsApp", "1", true));
    act(() => result.current.toggle("providerWhatsApp", "1", true));
    expect(
      lastReported(setOrderFormValues).patientWhatsAppNotificationTestIds,
    ).toEqual(["1"]);
    expect(
      lastReported(setOrderFormValues).providerWhatsAppNotificationTestIds,
    ).toEqual(["1"]);
    expect(
      lastReported(setOrderFormValues).patientSMSNotificationTestIds,
    ).toEqual([]);

    act(() => result.current.toggle("patientWhatsApp", "1", false));
    expect(
      lastReported(setOrderFormValues).patientWhatsAppNotificationTestIds,
    ).toEqual([]);
    expect(
      lastReported(setOrderFormValues).providerWhatsAppNotificationTestIds,
    ).toEqual(["1"]);
  });

  it("does not ask again for a test it already knows", async () => {
    serverAnswers([]);
    const { rerender } = renderHook(
      ({ samples }) => useResultReporting(samples, setOrderFormValues),
      { initialProps: { samples: [{ tests: [CBC] }] } },
    );
    await waitFor(() => expect(getFromOpenElisServer).toHaveBeenCalledTimes(1));

    rerender({ samples: [{ tests: [CBC] }] });
    expect(getFromOpenElisServer).toHaveBeenCalledTimes(1);

    rerender({ samples: [{ tests: [CBC, ESR] }] });
    await waitFor(() => expect(getFromOpenElisServer).toHaveBeenCalledTimes(2));
    expect(getFromOpenElisServer.mock.calls[1][0]).toBe(
      "/rest/TestNotificationConfig/raw/list?testIds=2",
    );
  });
});

describe("OrderResultReporting", () => {
  const selection = {
    patientEmail: ["1"],
    patientSMS: [],
    providerEmail: [],
    providerSMS: ["2"],
    patientWhatsApp: ["2"],
    providerWhatsApp: [],
  };

  const renderTable = (onToggle, sampleIndex = 0) =>
    render(
      <IntlProvider locale="en" messages={messages}>
        <OrderResultReporting
          selectedTests={[CBC, ESR]}
          sampleIndex={sampleIndex}
          selection={selection}
          onToggle={onToggle}
        />
      </IntlProvider>,
    );

  it("shows the ticks it is given", () => {
    renderTable(vi.fn());

    expect(document.getElementById("patientEmail_0_1")).toBeChecked();
    expect(document.getElementById("patientEmail_0_2")).not.toBeChecked();
    expect(document.getElementById("providerSMS_0_2")).toBeChecked();
    expect(document.getElementById("providerEmail_0_1")).not.toBeChecked();
  });

  it("tells the caller which test and box were changed", async () => {
    const onToggle = vi.fn();
    renderTable(onToggle);

    await userEvent.click(
      screen.getByLabelText("Email", { selector: "#patientEmail_0_2" }),
    );
    expect(onToggle).toHaveBeenCalledWith("patientEmail", "2", true);

    await userEvent.click(
      screen.getByLabelText("Email", { selector: "#patientEmail_0_1" }),
    );
    expect(onToggle).toHaveBeenCalledWith("patientEmail", "1", false);
  });

  it("offers WhatsApp for the patient and the requester", async () => {
    const onToggle = vi.fn();
    renderTable(onToggle);

    expect(document.getElementById("patientWhatsApp_0_2")).toBeChecked();
    expect(document.getElementById("patientWhatsApp_0_1")).not.toBeChecked();
    expect(document.getElementById("providerWhatsApp_0_1")).not.toBeChecked();

    await userEvent.click(
      screen.getByLabelText("WhatsApp", { selector: "#providerWhatsApp_0_1" }),
    );
    expect(onToggle).toHaveBeenCalledWith("providerWhatsApp", "1", true);

    await userEvent.click(
      screen.getByLabelText("WhatsApp", { selector: "#patientWhatsApp_0_2" }),
    );
    expect(onToggle).toHaveBeenCalledWith("patientWhatsApp", "2", false);
  });

  it("gives each sample's boxes their own ids", () => {
    renderTable(vi.fn(), 0);
    renderTable(vi.fn(), 1);

    expect(document.getElementById("patientEmail_0_1")).not.toBeNull();
    expect(document.getElementById("patientEmail_1_1")).not.toBeNull();
  });
});
