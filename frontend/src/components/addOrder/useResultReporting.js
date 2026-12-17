import { useCallback, useEffect, useRef, useState } from "react";
import { getFromOpenElisServer } from "../utils/Utils";

/**
 * Result reporting on the order form: which tests tell the patient and/or the
 * requester, by email, SMS or WhatsApp, when a result is validated.
 *
 * The server keeps one choice per test (not per sample), so the choices are
 * held here once for the whole order. Every sample's table shows and changes
 * the same lists, and one sample can no longer replace another's ticks.
 */

/** The kinds of box. The server names its options the same way. */
const KINDS = {
  patientEmail: true,
  patientSMS: true,
  providerEmail: true,
  providerSMS: true,
  patientWhatsApp: true,
  providerWhatsApp: true,
};

/** The order-form field that carries each kind's test ids. */
const ORDER_FIELDS = {
  patientEmail: "patientEmailNotificationTestIds",
  patientSMS: "patientSMSNotificationTestIds",
  providerEmail: "providerEmailNotificationTestIds",
  providerSMS: "providerSMSNotificationTestIds",
  patientWhatsApp: "patientWhatsAppNotificationTestIds",
  providerWhatsApp: "providerWhatsAppNotificationTestIds",
};

const NOTHING_TICKED = {
  patientEmail: [],
  patientSMS: [],
  providerEmail: [],
  providerSMS: [],
  patientWhatsApp: [],
  providerWhatsApp: [],
};

/**
 * @param samples the order's samples, each with its `tests`
 * @param setOrderFormValues the order form's state setter
 * @returns `selection` (test ids ticked per kind, as strings) and
 *   `toggle(kind, testId, checked)`
 */
export default function useResultReporting(samples, setOrderFormValues) {
  const [selection, setSelection] = useState(NOTHING_TICKED);
  // True once the tests' defaults are in or a box was changed. Until then the
  // order is left to the tests' own settings; reporting an empty choice would
  // switch them off.
  const [ready, setReady] = useState(false);
  const knownTestIds = useRef(new Set());
  const mounted = useRef(true);
  const orderSetter = useRef(setOrderFormValues);
  orderSetter.current = setOrderFormValues;

  useEffect(
    () => () => {
      mounted.current = false;
    },
    [],
  );

  const testIdsKey = [
    ...new Set(
      (samples || []).flatMap((sample) =>
        (sample.tests || []).map((test) => String(test.id)),
      ),
    ),
  ].join(",");

  // A test's default boxes are ticked the first time the test is on the order.
  useEffect(() => {
    const fresh = testIdsKey
      ? testIdsKey.split(",").filter((id) => !knownTestIds.current.has(id))
      : [];
    if (fresh.length === 0) {
      return;
    }
    fresh.forEach((id) => knownTestIds.current.add(id));

    getFromOpenElisServer(
      `/rest/TestNotificationConfig/raw/list?testIds=${fresh.join("&testIds=")}`,
      (configs) => {
        if (!mounted.current) {
          return;
        }
        if (!Array.isArray(configs)) {
          // Could not read them: ask again if the tests change.
          fresh.forEach((id) => knownTestIds.current.delete(id));
          return;
        }
        setSelection((previous) => {
          const next = { ...previous };
          configs.forEach((config) => {
            const testId = String(config.testId);
            if (!fresh.includes(testId)) {
              return;
            }
            // The server answers with one named property per option.
            Object.keys(KINDS).forEach((kind) => {
              const option = config[kind];
              if (
                option &&
                option.active &&
                option.notificationNature === "RESULT_VALIDATION" &&
                !next[kind].includes(testId)
              ) {
                next[kind] = [...next[kind], testId];
              }
            });
          });
          return next;
        });
        setReady(true);
      },
    );
  }, [testIdsKey]);

  const toggle = useCallback((kind, testId, checked) => {
    const id = String(testId);
    setSelection((previous) => {
      const others = previous[kind].filter((ticked) => ticked !== id);
      return { ...previous, [kind]: checked ? [...others, id] : others };
    });
    setReady(true);
  }, []);

  // The order form carries the choice to the server.
  useEffect(() => {
    if (!ready) {
      return;
    }
    orderSetter.current((previous) => {
      const next = { ...previous, customNotificationLogic: true };
      Object.keys(ORDER_FIELDS).forEach((kind) => {
        next[ORDER_FIELDS[kind]] = selection[kind];
      });
      return next;
    });
  }, [ready, selection]);

  return { selection, toggle };
}
