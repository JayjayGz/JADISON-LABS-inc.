# JADISON LABS inc.

## Jeffrey Gueyie (40315016) - Team Leader
## Adina Dogaru (40316687)
## Jason Lapointe (40273400)

## Waitlist

In **Patient management**, select a patient and choose **Join waitlist**. The booking menu also offers to save a request when no slots are available.

Set the `JADISON_STAFF_PASSWORD` environment variable before launching the app to enable **Staff waitlist**. Clinic staff use this shared password to open the menu, change priorities, and find patients to call for cancelled slots. Higher priorities appear first. Requests with equal priority appear in the order received.

Staff make the call and record the response in the CLI. The slot stays open for regular booking until an acceptance is saved. If a patient declines, staff can keep their request active for other slots or remove it.

## Clinic resources

Open **Clinic management → Resources** and select a clinic to set its capacity for **Exam Room A**, **Ultrasound Machine**, and **Assisting Nurse**. Capacity starts at zero. A room or machine can be enabled with capacity one. Nurse capacity is the number of assisting roles the clinic can supply at the same time.

Choose a service before searching for appointment times or making a waitlist offer. **Ultrasound** needs one of each resource for the appointment interval. **Standard Visit** has no added requirements. **Other service** keeps the option to enter a service name, with resource requirements applied to names that match a predefined service.

Bookings reserve resources until cancellation or the end of the time slot. Rescheduling checks capacity at the new slot. Existing bookings keep their original records and acquire the predefined reservations if they are rescheduled. Capacity is fixed across a clinic's bookable hours.

## Appointment arrival and finalization

Open an appointment from **View appointments** and select **Register arrival** to record the current clinic time. After check-in, select **Finalize appointment** and enter optional notes. Finalization is tracked separately from the booking status. The appointment details show the arrival, finalization, and any saved notes. Rescheduling an open appointment clears the previous check-in.

-----------------------------|
DEMO VIDEO LINK:             |
https://youtu.be/tedebLgGgqI |
-----------------------------|
