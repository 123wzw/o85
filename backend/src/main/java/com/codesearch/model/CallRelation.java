package com.codesearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CallRelation {
    private String callerId;
    private String callerName;
    private String calleeId;
    private String calleeName;
    private String callType;
    private String filePath;
    private Integer lineNumber;
}
