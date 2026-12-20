package com.shiv.chat_bakend.mapper;


import com.shiv.chat_bakend.dto.message.MessageHistoryRowDto;
import com.shiv.chat_bakend.dto.message.MessageReqDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import com.shiv.chat_bakend.dto.reaction.MessageReactionDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.model.ConversationEn;
import com.shiv.chat_bakend.model.MessageEn;
import com.shiv.chat_bakend.model.UserEn;

import java.util.List;

public class MessageMapper {
    public static MessageEn toMessageEn(MessageReqDto messageReqDto, UserEn sender, UserEn receiver, ConversationEn conversationEn){
        MessageEn messageEn=new MessageEn();
        messageEn.setContent(messageReqDto.getContent());
        messageEn.setSender(sender);
        messageEn.setReceiver(receiver);
        messageEn.setConversation(conversationEn);
        return messageEn;
    }

    public static MessageResDto toMessageResDto(MessageEn messageEn, MessageStatusEnum statusEnum, List<MessageReactionDto> reactions){
        MessageResDto messageResDto=new MessageResDto();
        messageResDto.setMessageId(messageEn.getId());
        messageResDto.setConversationId(messageEn.getConversation().getId());
        messageResDto.setContent(messageEn.getContent());
        messageResDto.setSenderId(messageEn.getSender().getUserId());
        messageResDto.setReceivedAt(messageEn.getSentAt());
        messageResDto.setDeletedFromEveryOne(messageEn.isDeletedForEveryOne());
        messageResDto.setEdited(messageEn.isEdited());
        messageResDto.setEditedAt(messageEn.getEditedAt());
        messageResDto.setStatus(statusEnum);
        messageResDto.setReactions(reactions);
        return messageResDto;
    }

    public static MessageResDto toMessageResDto(MessageHistoryRowDto row, MessageStatusEnum statusEnum, List<MessageReactionDto> reactions) {
        MessageResDto messageResDto = new MessageResDto();
        messageResDto.setMessageId(row.getId());
        messageResDto.setConversationId(row.getConversationId());
        messageResDto.setContent(row.getContent());
        messageResDto.setSenderId(row.getSenderId());
        messageResDto.setReceivedAt(row.getSentAt());
        messageResDto.setDeletedFromEveryOne(row.isDeletedForEveryOne());
        messageResDto.setEdited(row.isEdited());
        messageResDto.setEditedAt(row.getEditedAt());
        messageResDto.setStatus(statusEnum);
        messageResDto.setReactions(reactions);
        return messageResDto;
    }
}
