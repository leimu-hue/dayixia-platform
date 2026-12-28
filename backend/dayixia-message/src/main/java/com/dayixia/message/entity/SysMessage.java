package com.dayixia.message.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.api.enums.MessageSendStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 平台消息表实体（sys_message）。
 *
 * <p>一行表示「一个收件用户 × 一个渠道」的一条消息；未读与未发送状态由哨兵时间表达。
 */
@Getter
@Setter
@TableName("sys_message")
public class SysMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 收件用户 ID。
     */
    private Long userId;

    /**
     * 发送渠道。
     */
    private MessageChannel channel;

    /**
     * 业务类型。
     */
    private String bizType;

    /**
     * 业务关联 ID（本期为被审核用户 ID）。
     */
    private Long bizId;

    /**
     * 标题。
     */
    private String title;

    /**
     * 正文。
     */
    private String content;

    /**
     * 已读时间；哨兵时间表示未读。
     */
    private LocalDateTime readTime;

    /**
     * 发送状态。
     */
    private MessageSendStatus sendStatus;

    /**
     * 发送时间；哨兵时间表示尚未发送。
     */
    private LocalDateTime sendTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    @TableField("is_deleted")
    @TableLogic
    private Integer deleted;
}
