# ApprovalFlow — React Frontend

React 19 + Vite + React Router + Axios frontend for the Stage 5 Approval Workflow API (HttpOnly JWT cookie + CSRF protection).

## Live Deployment

- **Live Frontend (Vercel)**: https://approval-workflow-frontend-eosin.vercel.app
- **Upstream Backend API (Render)**: https://approval-workflow-app.onrender.com

## Features

- **Authentication**: HttpOnly `accessToken` cookie login, `XSRF-TOKEN` / `X-XSRF-TOKEN` CSRF protection, registration (`USER` role), and one-click sample login chips.
- **Role-based Dashboards & Navigation**: Tailored views and navigation menus for `USER`, `REVIEWER`, and `ADMIN`.
- **URL-Synced Request List**: Filter by status, priority, category, creator, reviewer, and "Assigned to me" (`?mine=1`) with server pagination stored in URL query parameters.
- **Request Lifecycle & Permissions**: Create/edit/delete drafts, submit for approval, approve/reject with notes/reasons, escalate after SLA due date, assign/reassign reviewers, close, and archive, driven by `src/utils/permissions.js`.
- **User Administration (`ADMIN`)**: Paginated user directory, edit name/email, and activate/deactivate accounts.

## Local Development

```bash
npm install
npm run dev
```

Vite runs on `http://localhost:5173` and proxies `/api/*` requests to `API_TARGET` configured in `.env` (`https://approval-workflow-app.onrender.com` by default). To point at a different backend locally, create `.env.local` with `API_TARGET=http://localhost:8080`.

## Production Build & Vercel Deployment

```bash
npm run build
npm run preview
```

- [`vercel.json`](./vercel.json): Configures the Vite build (`dist/`), routes `/api/(.*)` to `/api/proxy?__path=$1`, and falls back all non-API routes to `/index.html`.
- [`api/proxy.js`](./api/proxy.js): Vercel serverless function that forwards `/api/*` requests, cookies, and CSRF headers to `process.env.API_TARGET` (defaulting to `https://approval-workflow-app.onrender.com`) while keeping cookies first-party on the Vercel domain.

## Sample Accounts

Password for all sample accounts: `Password@123`

| Name | Email | Role |
|---|---|---|
| Priya | `admin@approvalflow.test` | `ADMIN` |
| Ravi | `ravi.reviewer@approvalflow.test` | `REVIEWER` |
| Meena | `meena.reviewer@approvalflow.test` | `REVIEWER` |
| Asha | `asha@approvalflow.test` | `USER` |
| Karthik | `karthik@approvalflow.test` | `USER` |
| Divya | `divya@approvalflow.test` | `USER` |
| Suresh | `suresh@approvalflow.test` | `USER` (inactive) |
