# Result Notifications: Email and WhatsApp

OpenELIS can tell a patient, the doctor who requested the tests, or both that
results are ready, by email, SMS or WhatsApp. This guide is for the people who
install and run the server: how to set up email and WhatsApp, choose who is told
for which tests, and check that messages go out.

The message only says that results are ready, for example _"Glucose results are
ready. Please contact your clinician or the laboratory."_ It never contains the
result value or the patient's name.

## How it works

1. A person validates a result (Results → Validation).
2. For each test, OpenELIS checks who should be told (see
   [Choose who is told](#choose-who-is-told)).
3. A message is queued for each person and channel. A background worker sends
   them within a few seconds and retries if the channel is down.
4. Every message, sent or failed, is listed on **Reports → Sent Messages**.

A message is only sent when the channel is set up, the test is set to tell that
person, and the person has an email address or phone number on file. A patient's
contact details are on the patient record; the requester's are on the order
(Requester's Email and Requester Phone).

## Set up email

Admin → Notifications → **Channels** → Email.

1. Enter your mail server: SMTP host, port, security, and the user name and
   password if it needs them.
2. Enter the sender address (and a sender name if you like).
3. Click **Save**, then **Send test** to an address you can read.

Gmail, Zoho and most hosted mail need an app password, not the account password.

## Set up WhatsApp

WhatsApp goes through [Twilio](https://www.twilio.com). You need a Twilio
account and a WhatsApp sender.

**To try it out (Twilio WhatsApp sandbox):**

1. In the Twilio console, open Messaging → Try it out → Send a WhatsApp message.
2. Each person you want to message sends the join code shown there to the
   sandbox number from their own WhatsApp, once.
3. Free text is allowed in the sandbox, so no template is needed.

**For real use:**

1. Register a WhatsApp Business sender with Twilio (Meta must approve it).
2. Create a **utility** message template, for example
   `{{1}} results are ready. Please contact your clinician or the laboratory.`
   and have it approved. Twilio gives it an ID that starts with `HX` (the
   Content SID). The template takes one variable: the test name.
3. Patients must have agreed to be contacted on WhatsApp.

A business can only start a chat with an approved template. Plain text is
rejected outside a 24-hour window, and the message shows as **Failed** on Sent
Messages (Twilio error 63016).

**In OpenELIS:**

1. Admin → Notifications → **Channels** → WhatsApp: enter the Twilio account SID
   and auth token, the sending number (for the sandbox, the sandbox number, with
   its country code), and your **Default country code** (for example `+91`). It
   is put in front of local phone numbers such as `98765 43210`. Leave _API
   address_ blank to use Twilio.
2. Admin → Notifications → **Templates** → _Patient results ready_ →
   **WhatsApp** view: enter the **WhatsApp template ID** (the `HX…` Content
   SID). Leave it blank in the sandbox to send the text as plain text.
3. Save, and use **Send test** on the WhatsApp channel.

Type the Twilio token yourself on the Channels page. It is stored encrypted and
never shown again.

## Choose who is told

**Defaults for a test:** Admin → **Test Notification Configuration** → pick a
test → tick any of Patient Email, Patient SMS, Patient WhatsApp, Provider Email,
Provider SMS, Provider WhatsApp. Provider means the requester.

**For one order:** the order form's **Result Reporting** section lists each test
with Email, SMS and WhatsApp boxes for the Patient and for the Requester. The
boxes start ticked from the test's defaults; change them for this order if you
need to. A test that appears in two samples of the same order has one setting.

## Check that it works

- **Reports → Sent Messages** shows each message, its status and any error.
- A message never appears if no one was set to be told, or if the person has no
  email or phone on file; look in the server log for "can't send … no phone on
  file".
- **Failed** with an authentication error: re-enter the token or password.
- **Failed** with a Twilio 63016 error: the number has not joined the sandbox,
  or a template ID is needed (see above).
- Phone numbers are sent in international form. If the number on file is local,
  the channel's Default country code is put in front of it.
