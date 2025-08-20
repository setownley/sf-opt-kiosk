# CEO Diagrams: Architecture and Prepay Flow

Below diagrams render directly on GitHub. Open this file in the repo UI to view. PNGs can be exported later.

## Architecture: POS, OPT/CRIND, Forecourt Controller, POSMaster, OPT API

```mermaid
flowchart TB
  subgraph OnSite[On‑site (at the store)]
    Customer[Customer at Pump]
    CRIND[CRIND (Card Reader in Dispenser)]
    OPT[OPT Kiosk & Service]
    IM30[Card Terminal]
    POS[POS Till]
    FC[Forecourt Controller]
    Pumps[Dispensers / Pumps]
  end

  subgraph Cloud[Cloud Services]
    OPTAPI[OPT API (Auth, Transactions, Receipts, Audit)]
    POSM[POSMaster (Pricing, Catalogs, Kiosk Mgmt)]
  end

  Customer --> CRIND
  CRIND -->|Start payment| OPT
  OPT <--> IM30
  OPT -->|Authorize prepay| FC
  POS -->|Authorize / Control| FC
  FC -->|Allow fueling| Pumps

  FC -->|Status & totals| OPT
  OPT -->|Print/Email receipt| CRIND

  OPT -->|Kiosk auth & validate| OPTAPI
  OPT -->|Receipts & audit| OPTAPI
  OPT <-->|Price & catalog sync| POSM

  POSM <-->|Uses| OPTAPI
```

## Prepay Sequence (CRIND → OPT → Forecourt)

```mermaid
sequenceDiagram
  autonumber
  participant C as Customer
  participant CR as CRIND
  participant O as OPT Service
  participant T as Card Terminal (IM30)
  participant FC as Forecourt Controller
  participant P as Pump
  participant OA as OPT API
  participant PM as POSMaster

  C->>CR: Select pump & amount
  CR->>O: Start payment
  O->>T: Initialize transaction
  T-->>O: Approval/Decline
  alt Approved
    O->>OA: Validate/record transaction
    OA-->>O: OK
    O->>FC: Authorize prepay for pump
    FC-->>O: Authorized
    O-->>CR: Display ready to fuel
    C->>P: Fuel
    P-->>FC: Totals
    FC-->>O: Fuel complete + totals
    O->>OA: Send receipt/audit
    O->>CR: Show receipt options
    O->>PM: Sync pricing/catalog (scheduled/periodic)
    PM-->>O: Pricing/Catalog updates (pull)
  else Declined
    O-->>CR: Show decline
  end
```

---

## PNG export options

- Option A (no install): Open https://mermaid.live, paste the corresponding `.mmd` file and Export → PNG
  - docs/diagrams/ceo-architecture.mmd
  - docs/diagrams/ceo-prepay-sequence.mmd
- Option B (VS Code): Install "Markdown Preview Mermaid Support", open this README, right‑click → Save as PNG
- Option C (CLI): Approve Node.js install, then run:
  - npx @mermaid-js/mermaid-cli -i docs/diagrams/ceo-architecture.mmd -o docs/diagrams/ceo-architecture.png
  - npx @mermaid-js/mermaid-cli -i docs/diagrams/ceo-prepay-sequence.mmd -o docs/diagrams/ceo-prepay-sequence.png

