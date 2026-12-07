package app.quaydesk.demo;

import java.util.List;
import java.util.Map;

import app.quaydesk.customer.Tier;
import app.quaydesk.ticket.Category;

/**
 * Invented demo content. The support team in this demo looks after a fictional
 * scheduling and timesheet product used by small and mid-sized businesses.
 * All companies and people below are made up.
 */
final class DemoCatalog {

    private DemoCatalog() {
    }

    static final String DEMO_PASSWORD = "demo1234";

    record Person(String name, String email, boolean admin, int joinedDaysAgo, Integer leftDaysAgo, double load) {
    }

    static final List<Person> TEAM = List.of(
            new Person("Nadia Brennan", "nadia@quaydesk.test", true, 540, null, 0.35),
            new Person("Tomasz Wiley", "tomasz@quaydesk.test", false, 480, null, 1.25),
            new Person("Priya Raman", "priya@quaydesk.test", false, 420, null, 1.1),
            new Person("Lucas Ferreira", "lucas@quaydesk.test", false, 390, null, 1.0),
            new Person("Hanna Okafor", "hanna@quaydesk.test", false, 300, null, 0.95),
            new Person("Owen Castillo", "owen@quaydesk.test", false, 210, null, 0.85),
            new Person("Mei Lindqvist", "mei@quaydesk.test", false, 45, null, 0.7),
            new Person("Grace Adeyemi", "grace@quaydesk.test", false, 600, 60, 1.0));

    record Company(String name, String email, Tier tier) {
    }

    static final List<Company> CUSTOMERS = List.of(
            new Company("Harbor & Pine Architects", "office@harborpine.example", Tier.GROWTH),
            new Company("Kestrel Dental Group", "it@kestreldental.example", Tier.ENTERPRISE),
            new Company("Brightwell Logistics", "helpdesk@brightwell.example", Tier.ENTERPRISE),
            new Company("Fennick Studio", "hello@fennick.example", Tier.STARTER),
            new Company("Morrow Field Services", "admin@morrowfield.example", Tier.GROWTH),
            new Company("Alder Street Bakery", "orders@alderbakery.example", Tier.STARTER),
            new Company("Quillon Legal", "practice@quillon.example", Tier.GROWTH),
            new Company("Saltmarsh Veterinary", "frontdesk@saltmarshvets.example", Tier.GROWTH),
            new Company("Ostrander Bike Works", "shop@ostranderbikes.example", Tier.STARTER),
            new Company("Redfern Property Care", "ops@redfernpc.example", Tier.ENTERPRISE),
            new Company("Tindall & Moss Engineering", "systems@tindallmoss.example", Tier.ENTERPRISE),
            new Company("Lumen Yoga Collective", "team@lumenyoga.example", Tier.STARTER),
            new Company("Copperleaf Catering", "kitchen@copperleaf.example", Tier.GROWTH),
            new Company("Westbrook Family Clinics", "practice.it@westbrookfc.example", Tier.ENTERPRISE),
            new Company("Pinecrest Schools Trust", "it.support@pinecrest.example", Tier.ENTERPRISE),
            new Company("Marlow Print House", "studio@marlowprint.example", Tier.STARTER),
            new Company("Cobalt Climbing Gym", "desk@cobaltclimb.example", Tier.STARTER),
            new Company("Haverly Home Care", "coordinators@haverly.example", Tier.GROWTH),
            new Company("Juniper Event Hire", "bookings@juniperhire.example", Tier.GROWTH),
            new Company("Ashby Freight Partners", "dispatch@ashbyfreight.example", Tier.GROWTH),
            new Company("Greystone Facilities", "service@greystonefm.example", Tier.ENTERPRISE),
            new Company("Wren & Oak Interiors", "studio@wrenoak.example", Tier.STARTER),
            new Company("Sundial Physio", "reception@sundialphysio.example", Tier.STARTER),
            new Company("Fieldhouse Sports Club", "manager@fieldhouse.example", Tier.GROWTH));

    record Issue(String subject, String description) {
    }

    static final Map<Category, List<Issue>> ISSUES = Map.of(
            Category.ACCESS, List.of(
                    new Issue("Locked out after turning on two-factor",
                            "One of our managers enabled two-factor yesterday and then lost her phone. She can't sign in at all. Can you reset it so she can set it up again?"),
                    new Issue("Company sign-in sends us back to the login page",
                            "Since this morning anyone using company sign-in is redirected straight back to the login screen. Password login still works."),
                    new Issue("New starter can't see the shared rota",
                            "We added a new team member on Monday. He can sign in, but the shared rota is empty for him while everyone else sees it."),
                    new Issue("Password reset email never arrives",
                            "Tried three times for the same user. Nothing in the inbox or spam. Other emails from you reach us fine."),
                    new Issue("Move account ownership to our new office manager",
                            "Our previous office manager left. Please transfer account ownership to the new one, she is already a user."),
                    new Issue("Contractor who left still gets notifications",
                            "The contractor finished last Friday. We deactivated him but he still receives notification emails."),
                    new Issue("'Too many attempts' for the whole office",
                            "Everyone in our main office gets 'too many sign-in attempts', even on the first try. We all share one internet connection."),
                    new Issue("Sign-in link in the invite has expired",
                            "Two new starters opened their invite after the weekend and the link says it has expired. Can you send fresh ones?"),
                    new Issue("Manager can't see her team's timesheets",
                            "A site manager was promoted last week. She can sign in but her team's timesheets don't show up for approval."),
                    new Issue("Mobile app logs us out every hour",
                            "Since Friday the mobile app asks staff to sign in again roughly every hour. The web version is fine.")),
            Category.BUG, List.of(
                    new Issue("Week view shows shifts one day late",
                            "Shifts created for Monday appear on Tuesday in the week view. The day view is correct. Started after the weekend."),
                    new Issue("Timesheet export stops at 10,000 rows",
                            "Exporting last month's timesheets gives a file that ends at exactly 10,000 rows. We have about 14,000 entries."),
                    new Issue("Attachments over 5 MB fail without an error",
                            "Uploading a 6 MB PDF shows the progress bar, then nothing. No error message and no file."),
                    new Issue("Dashboard widgets are blank on our wall tablets",
                            "On the tablets in the warehouse the dashboard loads but every widget is empty. It works on laptops."),
                    new Issue("Every comment sends two notification emails",
                            "Since the last update each comment on a task sends two identical emails to everyone watching it."),
                    new Issue("Search still returns archived projects",
                            "We archived old projects last month but they still show up in search and confuse the team."),
                    new Issue("Overtime total doesn't match daily hours",
                            "For two people the weekly overtime total is 1.5 hours higher than the sum of their daily entries."),
                    new Issue("Copying last week's rota duplicates holidays",
                            "When we copy last week's rota, approved holidays are copied across as normal shifts."),
                    new Issue("Printed rota cuts off the last column",
                            "Printing the weekly rota on A4 landscape drops Sunday entirely. It used to fit on one page."),
                    new Issue("Clock-in times shown in the wrong time zone",
                            "Our Lisbon site sees clock-in times one hour ahead. The location settings say Europe/Lisbon."),
                    new Issue("Saving a shift template does nothing",
                            "Clicking Save on a new shift template closes the dialog, but the template never appears in the list.")),
            Category.QUESTION, List.of(
                    new Issue("How do we archive projects in bulk?",
                            "We have around 300 finished projects. Is there a way to archive them in one go instead of one by one?"),
                    new Issue("Can clients comment without an account?",
                            "We'd like clients to comment on a shared plan without creating a login. Is that possible on our plan?"),
                    new Issue("Where do we change the address on receipts?",
                            "We moved offices and need the new address on our receipts from next month."),
                    new Issue("Can reminders default to one day before?",
                            "Staff keep forgetting to set reminders. Can we make 'one day before' the default for everyone?"),
                    new Issue("What happens to tasks when we remove a user?",
                            "If we remove someone who left, do their open tasks disappear or go back to the team?"),
                    new Issue("Is there a limit on custom fields?",
                            "We want to add about 25 custom fields to jobs. Will we hit a limit?"),
                    new Issue("Read-only access for our accountant",
                            "Our accountant needs to see timesheets but must not change anything. Which role should we use?"),
                    new Issue("How are bank holidays counted in overtime?",
                            "Does a shift on a bank holiday count towards weekly overtime, or is it paid separately?"),
                    new Issue("Can we split one location into two teams?",
                            "Our warehouse has a day crew and a night crew. Can they have separate rotas under one location?")),
            Category.INTEGRATION, List.of(
                    new Issue("Webhook deliveries failing with 401",
                            "Our endpoint started rejecting your webhooks with 401 after we rotated the signing secret. We updated it on our side too."),
                    new Issue("Calendar sync creates duplicate events",
                            "Recurring shifts show up twice in staff calendars since we reconnected the calendar sync."),
                    new Issue("Nightly API sync hits the rate limit",
                            "Our nightly sync now fails halfway through with 429 responses. Volume hasn't changed. What are the current limits?"),
                    new Issue("Directory sync created duplicate users",
                            "The directory sync created a second account for 12 people whose email address changed case."),
                    new Issue("Payroll export uses the wrong date format",
                            "The payroll export now writes MM/DD/YYYY. Our payroll system expects DD/MM/YYYY and rejects the file."),
                    new Issue("Accounting connector stopped after password change",
                            "We changed the password on the accounting side and the connector has shown an error since. Reconnecting doesn't help."),
                    new Issue("Webhook payload is missing the location id",
                            "The shift.updated webhook no longer includes location_id, which our script relies on."),
                    new Issue("CSV export from the API has an extra empty column",
                            "The /exports/hours endpoint started returning a trailing empty column, which breaks our import.")),
            Category.FEATURE_REQUEST, List.of(
                    new Issue("Site codes on shifts",
                            "We'd like to tag shifts with a site code so we can report hours per location."),
                    new Issue("Weekly summary email per team",
                            "Team leads would like a Monday email with last week's hours and open tasks for their team."),
                    new Issue("Bulk edit due dates",
                            "Moving the due dates of many tasks at once would save a lot of clicking when a project slips."),
                    new Issue("Dark theme in the mobile app",
                            "Our night shift staff have asked for a dark theme in the mobile app."),
                    new Issue("Approve timesheets from the phone",
                            "Managers are rarely at a desk. Approving timesheets from the mobile app would help a lot."),
                    new Issue("Export holiday balances",
                            "At year end we need to export the remaining holiday balance for each person."),
                    new Issue("Recurring shifts that skip bank holidays",
                            "It would help if recurring shifts could skip bank holidays automatically."),
                    new Issue("Notes visible only to managers",
                            "We'd like a private notes field on each person that only managers can read.")));

    static final List<String> WORK_NOTES = List.of(
            "Asked the customer for screenshots and the exact time it happened.",
            "Reproduced it on a test account. Writing up the steps for engineering.",
            "Customer is fine with the workaround for now.",
            "Called the customer and went through it together on a screen share.",
            "Checked the logs, nothing unusual on our side around that time.",
            "Waiting for the customer to tell us which users are affected.",
            "Linked to the known issue. Engineering has it in the current sprint.",
            "Sent the help article and offered a short call if it's still unclear.",
            "Customer sent a recording, it shows the problem clearly.",
            "Escalated to second line with the details we have so far.");

    static final Map<Category, List<String>> RESOLUTION_NOTES = Map.of(
            Category.ACCESS, List.of(
                    "Reset done, customer can sign in again.",
                    "Ownership transferred and confirmed with both people.",
                    "Allow-listed their office address, sign-in works again."),
            Category.BUG, List.of(
                    "Fix went out in today's release. Customer confirmed it works.",
                    "Corrected the data on their account and confirmed with the customer.",
                    "Workaround documented; permanent fix is scheduled. Customer is OK closing this."),
            Category.QUESTION, List.of(
                    "Explained the setting, customer is happy.",
                    "Sent step-by-step instructions, customer got it working.",
                    "Answered on a short call and followed up with the help article."),
            Category.INTEGRATION, List.of(
                    "Corrected the configuration on their side together. Verified the next sync.",
                    "Customer found the cause on their side (firewall rule).",
                    "Raised their limit temporarily and suggested batching the sync."),
            Category.FEATURE_REQUEST, List.of(
                    "Logged as a feature request and let the customer know it's on the list.",
                    "Added their vote to the existing request and shared the workaround.",
                    "Passed to product with their use case. Customer thanked us."));
}
