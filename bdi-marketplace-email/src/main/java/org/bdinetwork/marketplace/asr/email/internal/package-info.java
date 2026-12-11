/// Hidden implementation of the email module: the SMTP and Azure Communication Services
/// [org.bdinetwork.asr.common.EmailProvider] implementations. Sibling modules reach these providers through the SPI, not
/// through this package. Non-null by default (JSpecify `@NullMarked`).
@NullMarked
package org.bdinetwork.marketplace.asr.email.internal;

import org.jspecify.annotations.NullMarked;
