import React from "react";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@carbon/react";
import CustomCheckBox from "../common/CustomCheckBox";
import { useIntl } from "react-intl";

/**
 * One sample's result reporting table: for each test, whether the patient and
 * the requester are told by email, SMS or WhatsApp when the result is validated. The
 * ticks live in the order form (see useResultReporting); this only shows them.
 *
 * @param selectedTests the sample's tests
 * @param sampleIndex position of the sample, to keep box ids unique
 * @param selection test ids ticked per kind: patientEmail, patientSMS,
 *   providerEmail, providerSMS, patientWhatsApp, providerWhatsApp
 * @param onToggle called with (kind, testId, checked)
 */
const OrderResultReporting = ({
  selectedTests,
  sampleIndex = 0,
  selection,
  onToggle,
}) => {
  const intl = useIntl();
  const headers = [
    "",
    intl.formatMessage({ id: "patient.label" }),
    intl.formatMessage({ id: "requester.label" }),
  ];

  const box = (kind, idPrefix, testId, label) => (
    <CustomCheckBox
      id={`${idPrefix}_${sampleIndex}_${testId}`}
      checked={(selection[kind] || []).includes(testId)}
      onChange={(checked) => onToggle(kind, testId, checked)}
      label={label}
    />
  );

  return (
    <>
      <Table size="sm" useZebraStyles={false}>
        <TableHead>
          <TableRow>
            {headers.map((header, index) => (
              <TableHeader key={index}>{header}</TableHeader>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {selectedTests.map((test) => {
            const testId = String(test.id);
            return (
              <TableRow key={testId}>
                <TableCell>
                  <p>{test.name}</p>
                </TableCell>
                <TableCell>
                  {box("patientEmail", "patientEmail", testId, "Email")}
                  {box("patientSMS", "patientSMS", testId, "SMS")}
                  {box(
                    "patientWhatsApp",
                    "patientWhatsApp",
                    testId,
                    "WhatsApp",
                  )}
                </TableCell>
                <TableCell>
                  {box(
                    "providerEmail",
                    "providerEmail",
                    testId,
                    intl.formatMessage({ id: "provider.email" }),
                  )}
                  {box("providerSMS", "providerSMS", testId, "SMS")}
                  {box(
                    "providerWhatsApp",
                    "providerWhatsApp",
                    testId,
                    "WhatsApp",
                  )}
                </TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
    </>
  );
};

export default OrderResultReporting;
