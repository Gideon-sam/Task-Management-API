package com.growfin.task_management_api.dto.response;

import java.util.List;

// One page of GET /api/tasks. Send nextCursor as "after" to get the next page; it is null on the last page.
public record TaskPageResponse(List<TaskResponse> items, String nextCursor) {
}
