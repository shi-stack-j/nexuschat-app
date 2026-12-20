package com.shiv.chat_bakend.dto.message;

import com.shiv.chat_bakend.enums.MessageStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Scalar projection for batch delivery status lookups.
 */
@Getter
@AllArgsConstructor
public class MessageDeliveryStatusDto {
    private final Long messageId;
    private final MessageStatusEnum status;
}
