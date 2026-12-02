# Atlas of Morocco frontend

Follow [the PostgreSQL setup](README.md#run-locally) and open the Spring Boot URL. Directory entries come from PostgreSQL. OpenStreetMap places and tiles remain live and read-only. The landing map also uses a bundled geographic snapshot with attribution.

## React development

The editable React source is in `frontend/`. Spring Boot serves the bundled frontend at the same page URLs and API origin.

```sh
npm ci
npm run build
npm test
npm run check
```

Use Node.js 24 to run the frontend tests. Run `npm run build` after changing JSX and keep the generated `src/main/resources/static/app.js` with the source change. A normal Spring Boot build uses this checked-in bundle without installing Node.js. `npm run check` verifies that the bundle matches the JSX source. Restart Spring Boot after rebuilding if it is serving copied resources from `target/classes`.

| Entry point | Connected flow |
| --- | --- |
| Tourism and Education | Search and filter real directory entries or explore live OpenStreetMap results |
| Sport events | View scheduled events, reserve available tickets for Admin confirmation, and cancel from **My bookings** |
| Jobs | View posted requirements and deadlines, and apply using an uploaded CV |
| Business | View companies and their published announcements |
| Account | Register or sign in, manage CVs, and see your favourites, reservations, and applications |
| Administration | Manage student records, catalogue entries and venue slots, make final application decisions, confirm or cancel bookings, grant Admin access, publish news, and view audit history and analytics |

The catalogue keeps selected records, map focus, and the return from a CV upload in browser history state. Back, Forward, and reload can restore that state in the same tab. A copied catalogue URL opens the list for that city. API requests still use the resource identifiers required by the backend, which checks authentication and record ownership.

Record lists offer 15 or 30 rows per page. Search and filters apply before pagination. The page-size selection is remembered for each list in the current tab.

A PostgreSQL-backed account is required for personal workflows. Select **Student account** during registration if you want to manage CVs and apply. An application keeps its original PDF. See the setup guide for provisioning the first administrator through PostgreSQL.

Open **Account → Profile** to edit your contact details, turn student status on or off, or change your password. Changing your email or password requires your current password and signs out other sessions. Turning off student status keeps your CVs and applications and pauses CV access and new applications until you turn it back on.

On a first visit, choose **Essential only**, **Accept all**, or **Customize**. The footer reopens **Cookie preferences**. Language can be set for the current tab. The optional language and personalization cookies remember your chosen language, city, and category between visits.

**Administration → Analytics** shows aggregate counts from opted-in visits when collection is enabled. The dashboard starts empty. Use its inclusive UTC date range to filter totals and breakdowns. The collector records no visitor identifiers or geolocation, so the location group is unknown for these visits.
