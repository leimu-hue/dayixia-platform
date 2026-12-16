package com.dayixia.fileresource.api;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 统一资源存取契约；业务调用方只持有资源 id 与流，不接触物理位置。
 *
 * <p>写入走「草稿 → 提交」两段式：{@link #begin} 返回未提交句柄，调用方写完内容后
 * {@link #commit} 使其可见，失败路径调 {@link #abort} 回收半成品。也可以直接用
 * {@link #save} 走一次写完即提交的便捷流程。
 *
 * <p>资源一经提交便只可通过 id 读取；调用方声明的 {@link ResourceLocation} 只用于归属校验、
 * 容量统计和删除登记，参与不到物理路径。
 */
public interface ResourceStore {

    /**
     * 便捷写入：开启草稿、写入内容并提交，任一步失败都会回收草稿。
     *
     * <p>内容原样写入，{@code metadata} 中的长度若已声明，提交时会与实写长度比对。
     *
     * @param location 资源的业务相对位置，不能为 {@code null}
     * @param content  待写入内容的输入流，不能为 {@code null}，本方法不负责关闭它
     * @param metadata 内容元数据，{@code null} 视作空元数据
     * @return 已提交资源的 id
     * @throws IllegalArgumentException 内容流为 {@code null}
     * @throws BusinessException        位置非法、长度与声明不一致或存储侧失败
     */
    default Long save(ResourceLocation location, InputStream content, ResourceMetadata metadata) {
        if (content == null) {
            throw new IllegalArgumentException("content must not be null");
        }
        ResourceDraft draft = begin(location, metadata);
        try (OutputStream output = draft.content()) {
            content.transferTo(output);
        } catch (IOException e) {
            abortSafely(draft, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        } catch (RuntimeException e) {
            abortSafely(draft, e);
            throw e;
        }
        return commit(draft);
    }

    /**
     * 开启一个未提交草稿，先登记为写入中状态，再返回只写句柄。
     *
     * <p>调用方必须随后选择 {@link #commit} 或 {@link #abort}；两者都没走到的草稿由后台补偿
     * 清理回收，不会长期占用存储。
     *
     * @param location 资源的业务相对位置，不能为 {@code null}
     * @param metadata 内容元数据，{@code null} 视作空元数据
     * @return 未提交草稿，不暴露物理存储位置
     * @throws BusinessException 位置非法或存储侧失败
     */
    ResourceDraft begin(ResourceLocation location, ResourceMetadata metadata);

    /**
     * 提交草稿，使其成为可读资源。
     *
     * <p>要求草稿的内容流已关闭；声明的长度与实际写入长度不一致时按失败处理。提交成功后
     * 资源转为可读状态，并返回其 id。
     *
     * @param draft {@link #begin} 返回且已写完的草稿
     * @return 已提交资源的 id
     * @throws BusinessException 草稿非法、未写完、长度不一致或资源已不可提交，失败时尽力回收草稿
     */
    Long commit(ResourceDraft draft);

    /**
     * 放弃草稿，关闭内容流并登记回收半成品。
     *
     * <p>可在失败路径上无条件调用；回收过程中出现的异常不会向外抛出，草稿会保留给后台清理重试。
     *
     * @param draft 待放弃的草稿
     */
    void abort(ResourceDraft draft);

    /**
     * 打开已提交资源的只读内容流。
     *
     * @param resourceId 资源 id
     * @return 内容输入流，调用方负责关闭
     * @throws BusinessException 资源不存在、未提交或已删除
     */
    InputStream openRead(Long resourceId);

    /**
     * 读取已提交资源的元数据。
     *
     * @param resourceId 资源 id
     * @return 内容类型与内容长度
     * @throws BusinessException 资源不存在、未提交或已删除
     */
    ResourceMetadata metadata(Long resourceId);

    /**
     * 读取已提交资源的元数据，并校验其归属位置。
     *
     * <p>用于按 id 取内容前确认资源确实属于调用方声明的业务位置，避免跨位置误用。
     *
     * @param resourceId       资源 id
     * @param expectedLocation 期望的业务相对位置，为 {@code null} 时不校验
     * @return 内容类型与内容长度
     * @throws BusinessException 资源不存在、未提交、已删除或不属于该位置
     */
    ResourceMetadata metadata(Long resourceId, ResourceLocation expectedLocation);

    /**
     * 校验已提交资源是否由指定用户创建且属于期望的业务位置。
     *
     * @param resourceId       资源 id
     * @param userId           期望的归属用户 id
     * @param expectedLocation 期望的业务相对位置，为 {@code null} 时不校验位置
     * @return 资源存在、位置匹配且创建人等于给定用户时为 true
     * @throws BusinessException 资源不存在、未提交、已删除或不属于该位置
     */
    boolean isOwnedBy(Long resourceId, Long userId, ResourceLocation expectedLocation);

    /**
     * 统计某业务位置下占用的字节数，包含写入中、可读和待删除的资源。
     *
     * @param location 业务相对位置，不能为 {@code null}
     * @return 占用字节数，无资源时为 0
     * @throws BusinessException 位置为 {@code null}
     */
    long sumSize(ResourceLocation location);

    /**
     * 登记删除资源，交由后台清理任务回收物理内容。
     *
     * <p>只做删除登记并立即返回，资源在清理完成前仍占容量；调用方不需要也不应该自行操作存储。
     *
     * @param resourceId 资源 id
     * @param reason     调用方提供的低敏清理原因
     * @throws BusinessException 资源 id 非法或原因为 {@code null}
     */
    void delete(Long resourceId, CleanupReason reason);

    /**
     * 放弃草稿并忽略回收时的异常，把它记到原始异常上作为抑制异常。
     *
     * @param draft 待放弃的草稿
     * @param cause 触发放弃的原始异常
     */
    private void abortSafely(ResourceDraft draft, Throwable cause) {
        try {
            abort(draft);
        } catch (RuntimeException cleanupError) {
            cause.addSuppressed(cleanupError);
        }
    }
}
