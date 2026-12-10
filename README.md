SMARTS+ — Website Description

Overview
SMARTS+ (Smart Monitoring and Attendance Recording Tracking System) is a web-based dashboard for tracking student attendance using RFID technology. The system is designed for the University of Cebu – Lapu-Lapu and Mandaue, providing real-time visibility into who is present, late, or absent across various monitoring points on campus.

Login Page
The login page is a clean, centered, single-column form. Users select their role (Lab Staff, Teacher, School Admin, or IT Admin), then enter their username and password. The page includes a theme toggle (light/dark mode), a "Remember me" checkbox, and a "Forgot password?" link that directs users to contact the IT Administrator. Upon successful login, a full-screen loading animation appears with the text "Logging in..." before transitioning to the dashboard. All input fields start empty, requiring the user to type their credentials.

Dashboard Overview
Once logged in, the dashboard greets the user by name (e.g., "Good evening, DEVELOPER") along with the current date. A prominent intro banner at the top displays the system's tagline: "Attendance, made simple and real-time." The dashboard is divided into several sections:

- KPI Cards: Four summary cards display key metrics — RFID scans today, students present, late arrivals, and SMS sent to parents. These currently show zero values, as the system is in a UI/UX design phase.
- Check-ins by Monitoring Point: A bar chart visualizes attendance across five locations (Computer Lab 1, Computer Lab 2, Lab 3 Networking, Main Entrance, and Library Gate).
- SMS Delivery: A circular progress ring shows delivery statistics (delivered, pending, failed) and remaining SMS credits.
- RFID Reader Status: A grid displays the online/offline status of each RFID reader at the monitoring points.
- Recent Reports: A section for downloading attendance reports (currently showing empty states).

Navigation & Sidebar
The left sidebar is organized into labeled sections:
- **Main**: Dashboard, Attendance Records, Monitoring Points, Reports
- **Communication**: SMS Notifications
- **Administration**: Students & Cards, User Accounts, System Settings

Each navigation item includes an icon, and menu visibility adapts based on the user's selected role. Clicking any item triggers a smooth loading overlay with a spinner before displaying the corresponding content. A "Log out" button appears at the bottom.

**Notifications**
A bell icon in the top bar opens a notification panel that slides in from the right. This panel displays recent events such as late arrivals, new RFID check-ins, offline readers, and SMS delivery confirmations. Users can mark all notifications as read.

**Responsive Design & Interactions**
The entire website is fully responsive, working seamlessly on phones, tablets, and laptops. The sidebar collapses into a hamburger menu on smaller screens. Buttons and cards feature smooth hover animations (lift and shadow effects). The login page includes a subtle 3D tilt effect on desktop. Theme switching between light and dark modes is available on both the login and dashboard screens.

**Purpose**
The SMARTS+ system aims to streamline attendance monitoring by automatically recording RFID taps in real time and instantly notifying parents via SMS when students check in or arrive late. The interface is built with a focus on clean UI and UX, ensuring staff can quickly see who is in class and respond to attendance issues efficiently.