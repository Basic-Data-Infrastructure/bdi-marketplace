package org.bdinetwork.marketplace.asr.email.internal;

import io.quarkus.qute.i18n.Message;
import io.quarkus.qute.i18n.MessageBundle;
import io.quarkus.qute.i18n.MessageParam;

/// The Core email wording. Messages that name the network are declared without a template: their neutral text is in
/// this module's `messages/msg.properties`, which an application's own `messages/msg*.properties` overrides. A template
/// declared here would win over the application's default-locale file.
@MessageBundle("msg")
public interface Messages {

    @Message("Dear {name},")
    String emailGreeting(@MessageParam("name") Object name);

    @Message("Created")
    String emailOnboardingStatusCreated();

    @Message("In progress")
    String emailOnboardingStatusInProgress();

    @Message("Needs review")
    String emailOnboardingStatusNeedsReview();

    @Message("Sent back")
    String emailOnboardingStatusSentBack();

    @Message("Approved")
    String emailOnboardingStatusApproved();

    @Message("Declined")
    String emailOnboardingStatusDeclined();

    @Message("Your application for {legalName} is now under review by the register team.")
    String emailOnboardingSubmittedBody(@MessageParam("legalName") Object legalName);

    @Message("We will email you as soon as there is an update. Nothing is needed from you right now.")
    String emailOnboardingSubmittedFooter();

    @Message("{legalName} is now an active participant in the association register.")
    String emailOnboardingApprovedBody(@MessageParam("legalName") Object legalName);

    @Message("You can start sharing and accessing trade data with verified partners across the network.")
    String emailOnboardingApprovedFooter();

    @Message("The application for {legalName} did not meet the acceptance criteria for the association register.")
    String emailOnboardingRejectedBody(@MessageParam("legalName") Object legalName);

    @Message("Reason given by the reviewer")
    String emailOnboardingRejectedReason();

    @Message("We could not fully verify the application for {legalName} yet. A reviewer has sent it back with a question.")
    String emailOnboardingChangesRequestedBody(@MessageParam("legalName") Object legalName);

    @Message("Note from the reviewer")
    String emailOnboardingChangesRequestedNote();

    @Message("Cancelled")
    String emailOnboardingStatusCancelled();

    @Message("You can now log in to the participant portal and complete the application for {legalName}.")
    String emailOnboardingInProgressBody(@MessageParam("legalName") Object legalName);

    @Message("We ask for your organisation details, how you verify your identity, and the documents that support your application.")
    String emailOnboardingInProgressFooter();

    @Message("You withdrew the application for {legalName}, so it is no longer being processed. Nothing further is expected from you.")
    String emailOnboardingCancelledBody(@MessageParam("legalName") Object legalName);

    @Message("Reason:")
    String emailOnboardingCancelledReason();

    @Message("You can start a new registration at any time.")
    String emailOnboardingCancelledFooter();

    @Message("Onboarding notification")
    String emailAdminGreeting();

    /// The words before the organisation name; the template sets the name itself in bold, escaped, so no message
    /// carries markup and nothing the applicant typed is ever rendered raw. The template fixes the order as lead, name,
    /// tail: a locale that needs the name elsewhere cannot be expressed by this pair, which is the price of keeping both
    /// markup and `.raw` out of the bundles.
    @Message("The onboarding request for")
    String emailOnboardingCancelledAdminBodyLead();

    /// The words after the organisation name.
    @Message("was cancelled and is now closed.")
    String emailOnboardingCancelledAdminBodyTail();

    @Message("Applicant:")
    String emailOnboardingCancelledAdminApplicant();

    @Message("Request:")
    String emailOnboardingCancelledAdminRequest();

    @Message("No action is required. The request stays on file for reference.")
    String emailOnboardingCancelledAdminFooter();

    @Message("The registration for {legalName} has not been confirmed yet. Set a password to activate the account and open your application.")
    String emailOnboardingReminderActivateBody(@MessageParam("legalName") Object legalName);

    @Message("The application for {legalName} is still open. Everything you entered has been saved, so you can pick up where you left off.")
    String emailOnboardingReminderCompleteBody(@MessageParam("legalName") Object legalName);

    @Message("We only start the review once you submit.")
    String emailOnboardingReminderCompleteFooter();

    @Message("This is a test email sent from the ASR core.")
    String emailTestBody();

    @Message("Data provided: {dataValue}")
    String emailTestData(@MessageParam("dataValue") Object dataValue);

    @Message("We have received your application")
    String email_onboarding_subject_needsreview();

    @Message("We need more information")
    String email_onboarding_subject_sentback();

    @Message("Your application has been approved")
    String email_onboarding_subject_approved();

    @Message("Your application has been declined")
    String email_onboarding_subject_declined();

    @Message("Complete your application")
    String email_onboarding_subject_inprogress();

    @Message("Your application has been cancelled")
    String email_onboarding_subject_cancelled();

    @Message("ASR Onboarding: A Request Was Cancelled")
    String email_onboarding_subject_cancelledadmin();

    @Message("Reminder: activate your account")
    String email_onboarding_subject_reminder_activate();

    @Message("You have been invited to register in the association register")
    String email_onboarding_subject_invitation();

    @Message("Reminder: complete your application")
    String email_onboarding_subject_reminder_complete();

    @Message("{legalName} has been suspended")
    String email_participant_subject_suspended(@MessageParam("legalName") Object legalName);

    @Message("{legalName} has been reactivated")
    String email_participant_subject_reactivated(@MessageParam("legalName") Object legalName);

    @Message("Your organisation has been suspended")
    String email_participant_subject_suspended_noname();

    @Message("Your organisation has been reactivated")
    String email_participant_subject_reactivated_noname();

    @Message("Hello,")
    String emailParticipantGreeting();

    @Message
    String emailParticipantSuspendedBody(@MessageParam("legalName") Object legalName);

    @Message("Reason:")
    String emailParticipantSuspendedReason();

    @Message("Your data and credentials are kept. Access is restored once the suspension is lifted.")
    String emailParticipantSuspendedFooter();

    @Message
    String emailParticipantReactivatedBody(@MessageParam("legalName") Object legalName);

    @Message("Motivation:")
    String emailParticipantReactivatedMotivation();

    @Message("Connected systems are not reactivated automatically. Reactivate each system individually in My systems.")
    String emailParticipantReactivatedFooter();

    @Message("Association register")
    String asrEmailBrandName();

    @Message("This is an automated message from the Association register. If you were not expecting it, you can safely ignore it.")
    String asrEmailAutomatedMessage();

    @Message("If the button does not work, copy this address into your browser:")
    String emailCtaFallback();

    @Message("Kind regards,")
    String emailSignOffRegards();

    @Message("The register team")
    String emailSignOffTeam();

    @Message
    String emailFooterNetwork();

    @Message("Privacy statement")
    String emailFooterPrivacy();

    @Message("Contact the register team")
    String emailFooterContact();

    @Message("{legalName} is now an active participant.")
    String emailPreheaderApproved(@MessageParam("legalName") Object legalName);

    @Message("Your application has been approved")
    String emailTitleApproved();

    @Message("Go to the portal")
    String emailCtaApproved();

    @Message("You received this email because you submitted an application for {legalName}.")
    String emailFooterApproved(@MessageParam("legalName") Object legalName);

    @Message("The application is no longer being processed.")
    String emailPreheaderCancelled();

    @Message("Your application has been cancelled")
    String emailTitleCancelled();

    @Message("Start a new registration")
    String emailCtaCancelled();

    @Message("You received this email because you cancelled the application for {legalName}.")
    String emailFooterCancelled(@MessageParam("legalName") Object legalName);

    @Message("The application did not meet the acceptance criteria.")
    String emailPreheaderDeclined();

    @Message("Your application has been declined")
    String emailTitleDeclined();

    @Message("Go to the portal")
    String emailCtaDeclined();

    @Message("You received this email because you submitted an application for {legalName}.")
    String emailFooterDeclined(@MessageParam("legalName") Object legalName);

    @Message("Your account is active. Continue where you left off.")
    String emailPreheaderInProgress();

    @Message("Your account is active")
    String emailTitleInProgress();

    @Message("Complete your application")
    String emailCtaInProgress();

    @Message("You received this email because you manage the application for {legalName}.")
    String emailFooterInProgress(@MessageParam("legalName") Object legalName);

    @Message("Your application is now with the register team.")
    String emailPreheaderNeedsReview();

    @Message("We have received your application")
    String emailTitleNeedsReview();

    @Message("View your application")
    String emailCtaNeedsReview();

    @Message("You received this email because you submitted an application for {legalName}.")
    String emailFooterNeedsReview(@MessageParam("legalName") Object legalName);

    @Message("Add what is asked and resubmit your application.")
    String emailPreheaderSentBack();

    @Message("We need more information")
    String emailTitleSentBack();

    @Message("Open your application")
    String emailCtaSentBack();

    @Message("You received this email because you submitted an application for {legalName}.")
    String emailFooterSentBack(@MessageParam("legalName") Object legalName);

    @Message("Your account is still waiting to be activated.")
    String emailPreheaderReminderActivate();

    @Message("Your account is waiting to be activated")
    String emailTitleReminderActivate();

    @Message("Log in to continue")
    String emailCtaReminderActivate();

    @Message("You received this email because the registration for {legalName} has not been activated yet.")
    String emailFooterReminderActivate(@MessageParam("legalName") Object legalName);

    @Message("Registration received")
    String emailEyebrowReminderActivate();

    @Message("Confirm this new application")
    String email_onboarding_subject_confirm_application();

    @Message("A new application was submitted under this email address.")
    String emailPreheaderConfirmApplication();

    @Message("A new application was submitted using your email address")
    String emailTitleConfirmApplication();

    @Message("A new onboarding request for {legalName} was submitted in the association register with your email address as the contact. Log in to review it and let us know if it's yours.")
    String emailOnboardingConfirmApplicationBody(@MessageParam("legalName") Object legalName);

    @Message("If you do not recognise this application, you can ignore this email. Nothing happens without your confirmation.")
    String emailOnboardingConfirmApplicationFooter();

    @Message("Log in to review")
    String emailCtaConfirmApplication();

    @Message("You received this email because a new application named your email address as the contact.")
    String emailFooterConfirmApplication();

    @Message("Confirmation needed")
    String emailEyebrowConfirmApplication();

    @Message("Your application has not been submitted yet.")
    String emailPreheaderReminderComplete();

    @Message("Your application is not finished yet")
    String emailTitleReminderComplete();

    @Message("Finish your application")
    String emailCtaReminderComplete();

    @Message("You received this email because the application for {legalName} has not been submitted yet.")
    String emailFooterReminderComplete(@MessageParam("legalName") Object legalName);

    @Message("In progress")
    String emailEyebrowReminderComplete();

    @Message
    String emailPreheaderSuspended();

    @Message("Your organisation, {legalName}, has been suspended")
    String emailTitleSuspended(@MessageParam("legalName") Object legalName);

    @Message("You received this email because you are the contact for {legalName} in the association register.")
    String emailFooterSuspended(@MessageParam("legalName") Object legalName);

    @Message("Your organisation has been suspended")
    String emailTitleSuspendedNoName();

    @Message("You received this email because you are the contact for your organisation in the association register.")
    String emailFooterSuspendedNoName();

    @Message("Suspended")
    String emailEyebrowSuspended();

    @Message
    String emailPreheaderReactivated();

    @Message("{legalName} has been reactivated")
    String emailTitleReactivated(@MessageParam("legalName") Object legalName);

    @Message("You received this email because you are the contact for {legalName} in the association register.")
    String emailFooterReactivated(@MessageParam("legalName") Object legalName);

    @Message("Your organisation has been reactivated")
    String emailTitleReactivatedNoName();

    @Message("You received this email because you are the contact for your organisation in the association register.")
    String emailFooterReactivatedNoName();

    @Message("Active")
    String emailEyebrowReactivated();

    @Message("your organisation")
    String emailOrganisationFallback();

    @Message("an unnamed organisation")
    String emailOrganisationFallbackAdmin();

    @Message("Your organisation is now an active participant in the association register.")
    String emailOnboardingApprovedBodyNoName();

    @Message("Your organisation is now an active participant.")
    String emailPreheaderApprovedNoName();

    @Message
    String emailParticipantSuspendedBodyNoName();

    // The invitation an invited applicant is mailed (TDR-CORE-0076).
    @Message("You have been invited to the Association register. Activate your account to get started.")
    String emailPreheaderInvitation();

    @Message("Invited")
    String emailEyebrowInvitation();

    @Message("You have been invited to register")
    String emailTitleInvitation();

    @Message("An administrator has added {legalName} to the Association register so you can take part.")
    String emailInvitationBody(@MessageParam("legalName") Object legalName);

    @Message("An administrator has started an application for your organisation in the Association register.")
    String emailInvitationBodyNoName();

    @Message("Activate your account, set a password and complete your registration as a participant.")
    String emailInvitationAction();

    @Message("After you click the button, we send you a one-time access code by email. Enter it to set your password.")
    String emailInvitationAccessCode();

    @Message("Activate account")
    String emailCtaInvitation();

    @Message("You received this email because an administrator added {legalName} to the Association register.")
    String emailFooterInvitation(@MessageParam("legalName") Object legalName);
}
