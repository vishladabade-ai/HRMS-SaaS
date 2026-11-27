{{- define "hrms-service.name" -}}
{{- default .Release.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "hrms-service.labels" -}}
app.kubernetes.io/name: {{ include "hrms-service.name" . }}
app.kubernetes.io/part-of: hrms
app.kubernetes.io/version: {{ .Values.image.tag | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end -}}

{{- define "hrms-service.selector" -}}
app.kubernetes.io/name: {{ include "hrms-service.name" . }}
{{- end -}}
