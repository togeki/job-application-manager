
package com.togeki.jobmanager.todo;

import jakarta.validation.constraints.NotNull;

// Task form for the global workspace
public class WorkspaceTodoForm extends TodoForm {

    @NotNull(message = "応募先を選択してください。")
    private Long applicationId;

    private Long todoId;

    public Long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(Long applicationId) {
        this.applicationId = applicationId;
    }

    public Long getTodoId() {
        return todoId;
    }

    public void setTodoId(Long todoId) {
        this.todoId = todoId;
    }
}
