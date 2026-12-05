# Design System

Status: Complete

Applies to the minimal React frontend (`frontend/`). Built with Tailwind CSS + shadcn/ui (Radix primitives); tokens below are CSS variables consumed by the Tailwind config.

## Tone and brand

- Direction C: **dense marketplace**. Compact lists, search and filters first, seller info visible on every item, data over decoration.
- Dark top bar with a prominent search field; content area light.
- One accent (indigo) for primary actions, links, prices and focus. Everything else neutral gray.
- Engineering touch: the **saga status panel** on checkout and order detail shows the live saga steps (Reserved → Paid → Split per seller) and any compensation.
- Copy: short, sentence case, verb-first buttons ("Place order", "Mark shipped"), no exclamation marks, errors say what happened and what to do.

## Color tokens (light + dark)

| Token | Light | Dark | Use |
|---|---|---|---|
| `--background` | `#FFFFFF` | `#0B0F19` | Page |
| `--surface` | `#F9FAFB` | `#111827` | Cards, list rows hover |
| `--topbar` | `#111827` | `#030712` | Header bar |
| `--foreground` | `#111827` | `#F3F4F6` | Body text |
| `--muted-foreground` | `#6B7280` | `#9CA3AF` | Secondary text, seller names |
| `--border` | `#E5E7EB` | `#1F2937` | Dividers, inputs |
| `--primary` | `#4F46E5` (indigo-600) | `#818CF8` (indigo-400) | Primary buttons, links, prices |
| `--primary-hover` | `#4338CA` | `#A5B4FC` | |
| `--primary-foreground` | `#FFFFFF` | `#0B0F19` | Text on primary |
| `--ring` | `#6366F1` | `#A5B4FC` | Focus ring |
| `--success` | `#047857` | `#34D399` | Saga step done, in stock |
| `--warning` | `#B45309` | `#FBBF24` | Low stock, pending |
| `--danger` | `#B91C1C` | `#F87171` | Errors, failed saga step, out of stock |

All text/background pairs above meet WCAG AA (4.5:1 body, 3:1 large text and UI). Verified with a contrast check before merging any token change.

## Typography scale

- Sans: **Inter** (self-hosted, `font-feature-settings: "tnum"` on prices and tables).
- Mono: **JetBrains Mono** for order IDs, SKUs, tracking numbers.

| Token | Size / line height | Weight | Use |
|---|---|---|---|
| `text-xs` | 12 / 16 | 400 | Meta, badges |
| `text-sm` | 14 / 20 | 400 | Default body in lists and tables |
| `text-base` | 16 / 24 | 400 | Forms, product description |
| `text-lg` | 18 / 28 | 500 | Card titles, prices on detail |
| `text-xl` | 20 / 28 | 600 | Section headings |
| `text-2xl` | 24 / 32 | 600 | Page titles |

## Spacing and radius scale

- Spacing: Tailwind 4px base. Dense UI uses 2 (8px) and 3 (12px) inside rows, 4 (16px) between blocks, 6 (24px) between sections.
- Row height in lists: 56px (image 40px).
- Radius: `--radius-sm` 4px (inputs, buttons, badges), `--radius-md` 6px (cards, panels), `--radius-full` for avatars and status dots. No pill buttons.
- Shadows: none on rows; `shadow-sm` only on popovers and dialogs.

## Core components

From shadcn/ui unless noted:
- Button (primary, secondary, ghost, destructive), Input, Select, Checkbox, Label, Form (with inline errors)
- Top bar with search (custom), Category sidebar filters (custom), Price range filter
- Product list row (custom): image, name, seller, stock badge, price
- Product detail with variant selector
- Pagination (always on lists), Table (orders, ledger, stock)
- Badge (order status, stock status), Toast, Dialog, Dropdown menu, Tabs, Skeleton
- Cart drawer (Sheet)
- **Saga status panel** (custom): ordered steps with icon + label + timestamp, states pending / in progress / done / failed / compensated; polls order status every 1 s during checkout, then stops
- Empty state (custom): headline, one line, one action
- Every data view has loading (Skeleton) and error (message + retry) states

## Responsive breakpoints

Mobile-first, Tailwind defaults:

| Breakpoint | Min width | Layout |
|---|---|---|
| base | 0 | Single column, filters in a sheet |
| `sm` | 640px | Wider rows |
| `md` | 768px | Filters sidebar visible |
| `lg` | 1024px | Sidebar + list + cart summary |
| `xl` | 1280px | Max content width 1200px, centered |

## Accessibility target

- **WCAG 2.2 AA.**
- Visible focus ring (2px `--ring` with offset) on every interactive element; full keyboard navigation; skip-to-content link.
- Tap targets at least 24×24px (44×44 on mobile primary actions).
- aria labels on icon-only buttons; status changes in the saga panel announced via `aria-live="polite"`.
- Color never the only signal: status badges carry text and icons.
- Forms: labels always visible, errors linked with `aria-describedby`.
- Respect `prefers-reduced-motion`.
- Automated check: axe-core in Playwright E2E tests.

## Languages / i18n

- English only in v1. Strings kept in one `src/i18n/en.ts` file so a Spanish file can be added later without refactoring.
- Prices formatted with `Intl.NumberFormat('en-US', { style: 'currency', currency })`; dates with `Intl.DateTimeFormat`.

## Icons and imagery

- Icons: **Lucide** (shadcn default), 16px in rows, 20px in buttons, `aria-hidden` when decorative.
- Product images: free stock photos seeded to S3 (prod) / local folder (dev), served via CloudFront, 1:1 aspect, WebP, lazy-loaded with fixed dimensions to avoid layout shift. Gray placeholder with product initial when missing.
- No illustrations or decorative imagery.
- Dark mode: follows system with a manual toggle in the top bar; choice stored in localStorage.
