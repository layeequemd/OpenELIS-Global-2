# Online Payment with Razorpay

OpenELIS can ask patients to pay for an order online through
[Razorpay](https://razorpay.com) payment links. This guide is for the people who
install and run the server: how to switch it on, connect it to Razorpay, and
check that it works.

Online payment is **off by default**. Until you switch it on, order entry works
exactly as before and no payment links are created. The Payment panel still
appears on the order screens; pressing **Create payment link** there shows
"Online payment is not enabled on this server."

## How it works

1. When an order is saved, OpenELIS adds up the prices of its tests and panels,
   adds GST, and asks Razorpay for a payment link. This happens in the
   background after the order is saved, so saving is never slowed down or
   blocked by Razorpay.
2. The order screens show a **Payment** panel with the subtotal, GST, total, the
   status and the link. Staff can copy the link and send it to the patient, or
   OpenELIS can have Razorpay send it by SMS and email (see
   [Sending the link to the patient](#sending-the-link-to-the-patient)).
3. The patient pays on Razorpay's page. Razorpay then calls OpenELIS back (a
   _webhook_) and the order's payment becomes **Paid**.
4. An administrator can refund a paid order in full from the Payment panel. The
   payment becomes **Refunded** when Razorpay confirms the refund.

All amounts are in Indian rupees (INR). Payment details stay inside OpenELIS and
are not shared over FHIR.

## Before you start

You need:

- A Razorpay account, with **test mode** and **live mode** API keys (Razorpay
  Dashboard → Account & Settings → API Keys).
- A public HTTPS address for your OpenELIS server that Razorpay can reach, for
  the webhook. If the server is only reachable inside your network, see
  [Server without a public IP](#server-without-a-public-ip-cloudflare-tunnel).
  Without a webhook, links can still be created, but payments are not marked
  Paid automatically (staff can use **Check with Razorpay**, described below,
  instead).

## 1. Add the Razorpay settings

The keys are secrets. Put them in the server's `extra.properties` file, never in
`application.properties` or anywhere else that is committed to git.

Create `volume/properties/extra.properties` next to your `docker-compose.yml`:

```properties
# Razorpay online payment
org.openelisglobal.payment.razorpay.enabled=true
org.openelisglobal.payment.razorpay.keyId=rzp_test_XXXXXXXXXXXXXX
org.openelisglobal.payment.razorpay.keySecret=your-key-secret
org.openelisglobal.payment.razorpay.webhookSecret=a-long-random-string-you-choose
```

OpenELIS reads the file from `/run/secrets/extra.properties` inside its
container. The standard `docker-compose.yml` does not mount it, so add it as a
secret of the OpenELIS service (`oe.openelis.org`), next to `common.properties`:

```yaml
services:
  oe.openelis.org:
    secrets:
      - source: initial-admin-password
      - source: common.properties
      - source: extra.properties # add this line

secrets:
  # ... the existing secrets ...
  extra.properties: # and this entry
    file: ./volume/properties/extra.properties
```

Then recreate the OpenELIS container so it picks up the new secret:

```bash
docker compose up -d --force-recreate oe.openelis.org
```

### All settings

| Property                                            | Default                       | Meaning                                                                                                        |
| --------------------------------------------------- | ----------------------------- | -------------------------------------------------------------------------------------------------------------- |
| `org.openelisglobal.payment.razorpay.enabled`       | `false`                       | Switches online payment on. It also needs `keyId` and `keySecret`; without them it stays off.                  |
| `org.openelisglobal.payment.razorpay.keyId`         | _(empty)_                     | Razorpay API key id: `rzp_test_…` for test mode, `rzp_live_…` for live mode.                                   |
| `org.openelisglobal.payment.razorpay.keySecret`     | _(empty)_                     | The secret that goes with the key id.                                                                          |
| `org.openelisglobal.payment.razorpay.webhookSecret` | _(empty)_                     | The secret you enter for the webhook in the Razorpay Dashboard (step 2). Webhooks are refused without a match. |
| `org.openelisglobal.payment.razorpay.notify`        | `false`                       | Have Razorpay send the link to the patient by SMS and email. See below.                                        |
| `org.openelisglobal.payment.razorpay.baseUrl`       | `https://api.razorpay.com/v1` | Razorpay's API address. Leave as it is.                                                                        |
| `org.openelisglobal.payment.gst.rate`               | `18`                          | GST rate in percent, added on top of the test prices.                                                          |

## 2. Add the webhook in Razorpay

The webhook is how Razorpay tells OpenELIS that a link was paid, cancelled or
expired, or that a refund went through.

In the Razorpay Dashboard, go to **Account & Settings → Webhooks → Add New
Webhook** and enter:

- **Webhook URL:**
  `https://<your-server>/api/OpenELIS-Global/rest/payments/razorpay/webhook`
- **Secret:** exactly the same value as `webhookSecret` in `extra.properties`.
- **Active events:**
  - `payment_link.paid`
  - `payment_link.cancelled`
  - `payment_link.expired`
  - `refund.processed`

Other events are accepted and ignored.

Test mode and live mode have **separate** webhook lists in the Dashboard. Add
the webhook in each mode you use. You enter the URL once; it only needs changing
if your server's address changes.

The webhook address does not need a login: Razorpay is not an OpenELIS user.
Instead, every call is checked against the webhook secret, and a call with a
wrong signature is refused with HTTP 400 and changes nothing. Each Razorpay
event is applied once; if Razorpay sends the same event again, it is ignored.

## 3. Set prices and GST

Payment links are created only for orders whose tests all have a price.

- **Test prices:** Test Catalogue Editor → the test → **Price (INR)**.
- **Panel prices:** Panel Editor → the panel → **Price (INR)**. When an ordered
  panel has a price, the patient pays the panel price once instead of the prices
  of its tests. Tests ordered outside a priced panel are charged their own
  price.

Prices are in rupees with at most two decimals (for example `1250` or
`1250.50`), up to ₹10,00,000.

If an order has a test without a price, no link is created, and the Payment
panel lists the tests that need one. Once they are priced, staff can press
**Create payment link**.

GST is added on top of the prices at `org.openelisglobal.payment.gst.rate`
percent (18% by default). The Payment panel shows the subtotal, the GST and the
total. Each payment keeps the amounts it was created with, so changing a price
or the GST rate later does not change links that already exist.

## Sending the link to the patient

By default (`notify=false`) OpenELIS sends Razorpay only the amount and the lab
number. Staff copy the link from the Payment panel and send it to the patient
themselves.

With `org.openelisglobal.payment.razorpay.notify=true`, OpenELIS also sends the
patient's **phone number and email** (when the patient record has them) so that
Razorpay can send the link by SMS and email. The patient's name and the tests
ordered are never sent. Check that this is allowed under your data-protection
rules before you switch it on.

## Who can do what

| Action                                     | Roles                           |
| ------------------------------------------ | ------------------------------- |
| See an order's payment                     | Reception, Global Administrator |
| Create a payment link, Check with Razorpay | Reception, Global Administrator |
| Refund                                     | Global Administrator            |

Users without one of these roles do not see the Payment panel.

Refunds are always for the full amount paid. Partial refunds are not supported.

## Test mode first, then live

1. Start with your **test mode** keys (`rzp_test_…`) and a test-mode webhook.
   Razorpay's test checkout lets you pay without real money; **Netbanking → any
   bank → Success** works reliably.
2. Check the whole cycle: price a test, save an order, pay the link, refund it
   as an administrator. The panel should go from Awaiting payment to Paid to
   Refunded.
3. To go live, replace `keyId` and `keySecret` with the live keys, add a webhook
   in **live mode** with the live webhook secret, update `webhookSecret`, and
   recreate the OpenELIS container.

Links created with test keys stay test-mode links. After switching to live keys,
create a new link for any order that still needs paying.

## Reverse proxy

Razorpay signs the exact bytes of each webhook, and OpenELIS checks the
signature over the body exactly as received. A proxy in front of OpenELIS must
pass the request body through unchanged:

- The standard nginx configuration (`volume/nginx/nginx-prod.conf`) proxies
  everything under `/api/` straight to OpenELIS and does not touch the body. No
  change is needed.
- If you use your own proxy, do not add body rewriting, re-encoding or
  compression of request bodies for
  `/api/OpenELIS-Global/rest/payments/razorpay/webhook`, and do not put a login
  in front of it. Webhook bodies are small (a few KB), so the default nginx body
  limit of 1 MB is enough.

See also [Run on Other Ports or Behind a Reverse Proxy](reverse-proxy.md).

## Server without a public IP: Cloudflare Tunnel

Many lab servers sit inside the hospital or lab network and have no public IP
address, so Razorpay cannot call the webhook directly. A
[Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/)
solves this without opening any port: a small `cloudflared` container on the
server opens an outbound connection to Cloudflare, and Cloudflare forwards
requests for one public address (for example `pay.yourlab.org`) through it.

Only the webhook is made public. Two layers make sure of that: the tunnel's
public hostname routes only the webhook path, and a small nginx "gate" in front
of OpenELIS accepts only `POST` on that path and answers 404 to everything else.
The rest of OpenELIS stays private.

```
Razorpay ──HTTPS──▶ Cloudflare (pay.yourlab.org)
                         │  outbound tunnel opened by the server
                    cloudflared ──▶ webhook gate (nginx) ──▶ OpenELIS
```

You need:

- A domain whose DNS is managed by Cloudflare. The free plan is enough. You can
  use a subdomain of a domain you already have (your website keeps working).
- Outbound HTTPS from the server to Cloudflare (ports 443 and 7844). No inbound
  ports.

### Create the tunnel

1. In the Cloudflare dashboard, open **Zero Trust → Networks → Tunnels → Create
   a tunnel**, choose **Cloudflared**, and give it a name such as
   `openelis-razorpay`.
2. On the install screen choose **Docker** and copy the token (the long value
   after `--token`). Save it on the server in
   `volume/properties/cloudflared.env`, as one line:

   ```properties
   TUNNEL_TOKEN=paste-the-token-here
   ```

   The token is a secret: anyone who has it can run your tunnel. Keep the file
   out of git.

3. On the tunnel's **Public hostname** tab, add a hostname:

   - **Subdomain / Domain:** for example `pay` and `yourlab.org`
   - **Path:** `^/api/OpenELIS-Global/rest/payments/razorpay/webhook$`
   - **Service:** type `HTTP`, URL `webhook-gate:8080`

   Cloudflare creates the DNS record for the subdomain itself.

4. If **Security → Bots → Bot Fight Mode** is on for the domain, turn it off, or
   add a WAF skip rule for the webhook path if your plan allows it. Otherwise
   Cloudflare may challenge Razorpay's calls, and they never reach OpenELIS.

### Run the gate and the tunnel

Create `volume/nginx/razorpay-webhook-gate.conf`:

```nginx
server {
  listen 8080;
  client_max_body_size 1m;
  location = /api/OpenELIS-Global/rest/payments/razorpay/webhook {
    limit_except POST { deny all; }
    proxy_pass https://oe.openelis.org:8443;
    proxy_ssl_verify off;
  }
  location / { return 404; }
}
```

Add the two services to your `docker-compose.yml`:

```yaml
services:
  webhook-gate:
    image: nginx:1.27-alpine
    restart: unless-stopped
    volumes:
      - ./volume/nginx/razorpay-webhook-gate.conf:/etc/nginx/conf.d/default.conf:ro
    depends_on:
      - oe.openelis.org

  cloudflared:
    image: cloudflare/cloudflared:2024.12.2
    restart: unless-stopped
    command: tunnel --no-autoupdate --protocol http2 run
    env_file: ./volume/properties/cloudflared.env
    depends_on:
      - webhook-gate
```

Then start them with `docker compose up -d webhook-gate cloudflared`. The
`cloudflared` log should show `Registered tunnel connection`. The tunnel
reconnects by itself after a restart or a network drop, and the address never
changes.

`--protocol http2` makes the tunnel use TCP instead of QUIC (UDP), which some
networks block or drop. You can leave it out if QUIC works on your network.

### Point Razorpay at it and check

Use `https://pay.yourlab.org/api/OpenELIS-Global/rest/payments/razorpay/webhook`
as the webhook URL in step 2. Then check:

- `https://pay.yourlab.org/` and any other path answer **404**, and a `GET` on
  the webhook path answers **403**: nothing else of OpenELIS is reachable.
- After a test payment, the OpenELIS log shows
  `Razorpay webhook event <id>: APPLIED` and the order shows **Paid**.

The server still needs outbound HTTPS to `api.razorpay.com` to create links and
refunds; the tunnel only carries the webhook in.

## Checking that it works

- **Logs:** every webhook is logged by `PaymentRestController` as
  `Razorpay webhook event <id>: <outcome>`. The outcomes are:
  - `APPLIED`: the payment was updated.
  - `DUPLICATE`: Razorpay sent an event that was already applied; nothing
    changed.
  - `IGNORED`: an event OpenELIS does not act on, or a change the payment rules
    do not allow (for example "cancelled" after "paid").
  - `REJECTED_SIGNATURE`: the signature did not match (HTTP 400).
  - `MALFORMED`: the call was missing its event id or was not valid JSON (HTTP
    400).
- **Razorpay Dashboard → Webhooks** shows each delivery and the response
  OpenELIS gave. Razorpay retries failed deliveries for a while, with growing
  gaps between attempts.

## Troubleshooting

**The panel says "Online payment is not enabled on this server."** `enabled` is
not `true`, or `keyId` or `keySecret` is empty, or OpenELIS cannot see
`extra.properties`. Check the secret is mounted (step 1) and that you recreated
the container afterwards.

**Payments stay "Awaiting payment" after the patient paid.** The webhook is not
arriving or is being refused:

- If the log shows `REJECTED_SIGNATURE`, the secret in the Razorpay Dashboard
  differs from `webhookSecret`. Enter the same value in both places.
- If the log shows nothing, Razorpay cannot reach the server. Check the webhook
  URL, DNS, the firewall and the proxy.

Once the webhook works, Razorpay's retries bring the payment up to date. For
orders whose retries have run out, press **Check with Razorpay** in the Payment
panel: OpenELIS asks Razorpay for the current state and applies it, with the
same rules as the webhook. It also picks up a refund that was confirmed while
the webhook was failing.

**"Razorpay could not be reached. Try again in a few minutes."** OpenELIS could
not reach `api.razorpay.com`, or Razorpay refused the request. Check that the
server can make outgoing HTTPS connections, and that the keys are correct and
belong to the mode (test or live) you intend.

## Known limits

- Indian rupees only; one GST rate for all tests.
- Full refunds only, by a Global Administrator.
- Each payment records only the id of the latest Razorpay event applied to it.
  That is enough to ignore repeated events, but it is not a full history of
  events; Razorpay's Dashboard keeps that.
