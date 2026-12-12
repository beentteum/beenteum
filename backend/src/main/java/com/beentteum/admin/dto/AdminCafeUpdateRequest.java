
package com.beentteum.admin.dto;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 카페 부분 수정 요청.
 *
 * 필드 미전송과 명시적인 null을 구분하기 위해
 * JSON 객체 형태로 수정 요청을 관리한다.
 */
public final class AdminCafeUpdateRequest {

    private final JsonNode body;

    public AdminCafeUpdateRequest(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT_VALUE,
                    "수정 요청은 JSON 객체여야 합니다."
            );
        }

        if (body.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT_VALUE,
                    "수정할 정보를 입력해 주세요."
            );
        }

        this.body = body.deepCopy();
    }

    /**
     * 해당 필드가 요청에 포함되었는지 확인한다.
     * 명시적으로 null을 전달한 경우에도 true를 반환한다.
     */
    public boolean hasField(String fieldName) {
        return body.has(fieldName);
    }

    /**
     * 해당 필드가 명시적으로 null인지 확인한다.
     */
    public boolean isExplicitNull(String fieldName) {
        return body.has(fieldName)
                && body.get(fieldName).isNull();
    }

    /**
     * 해당 필드의 JSON 값을 반환한다.
     * 미전송된 필드는 Java null을 반환한다.
     */
    public JsonNode getField(String fieldName) {
        JsonNode value = body.get(fieldName);
        return value == null ? null : value.deepCopy();
    }

    /**
     * 중첩 필드가 요청에 포함되었는지 확인한다.
     */
    public boolean hasNestedField(
            String parentField,
            String childField
    ) {
        JsonNode parent = body.get(parentField);

        return parent != null
                && parent.isObject()
                && parent.has(childField);
    }

    /**
     * 중첩 필드의 JSON 값을 반환한다.
     */
    public JsonNode getNestedField(
            String parentField,
            String childField
    ) {
        JsonNode parent = body.get(parentField);

        if (parent == null || !parent.isObject()) {
            return null;
        }

        JsonNode value = parent.get(childField);
        return value == null ? null : value.deepCopy();
    }

    /**
     * 전체 수정 요청의 복사본을 반환한다.
     */
    public JsonNode body() {
        return body.deepCopy();
    }
}
