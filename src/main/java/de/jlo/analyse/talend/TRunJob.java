package de.jlo.analyse.talend;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.dom4j.Element;

public class TRunJob extends Component {
	
	private Job referencedJob = null;
	private String referencedJobName = null;
	private List<String[]> contextParams = new ArrayList<>();
	
	public TRunJob(Job job, Element element) throws Exception {
		super(job, element);
		retrieveReferencedJob();
		retrieveContextParams(element);
	}

	/**
	 * Reads the table Context Param: per row the name of the child's context variable and the Java expression of its value.
	 */
	private void retrieveContextParams(Element element) {
		for (Element param : element.elements("elementParameter")) {
			if ("CONTEXTPARAMS".equals(param.attributeValue("name"))) {
				String[] entry = null;
				for (Element value : param.elements("elementValue")) {
					String ref = value.attributeValue("elementRef");
					if ("PARAM_NAME_COLUMN".equals(ref)) {
						entry = new String[] {value.attributeValue("value"), null};
						contextParams.add(entry);
					} else if ("PARAM_VALUE_COLUMN".equals(ref) && entry != null) {
						entry[1] = value.attributeValue("value");
					}
				}
			}
		}
	}

	/**
	 * @return the rows of the table Context Param: name of the child's context variable and the Java expression
	 * of the value (evaluated in the parent job), the values overwrite the transmitted whole context
	 */
	public List<String[]> getContextParams() {
		return Collections.unmodifiableList(contextParams);
	}

	/**
	 * @return the context the child job runs with: the Java expression of Dynamic context (USE_DYNAMIC_CONTEXT), else the selected context name
	 */
	public String getChildContextName() throws Exception {
		if ("true".equals(getComponentValueByName("USE_DYNAMIC_CONTEXT"))) {
			return getComponentValueByName("DYNAMIC_CONTEXT");
		}
		return getComponentValueByName("PROCESS:PROCESS_TYPE_CONTEXT");
	}

	public boolean isDynamicContext() throws Exception {
		return "true".equals(getComponentValueByName("USE_DYNAMIC_CONTEXT"));
	}
	
	public void retrieveReferencedJob() throws Exception {
		String referencedJobId = getComponentValueByName("PROCESS:PROCESS_TYPE_PROCESS");
		referencedJobName = getComponentValueByName("PROCESS");
		if (referencedJobId == null) {
			String version = getComponentValueByName("PROCESS:PROCESS_TYPE_VERSION");
			referencedJob = getJob().getProject().getJobByVersion(referencedJobName, version);
		} else {
			int pos = referencedJobId.indexOf(':');
			if (pos > 0) {
				referencedJobId = referencedJobId.substring(pos + 1);
			}
			referencedJob = getJob().getProject().getJobById(referencedJobId);
			if (isTransmitContext()) {
				try {
					referencedJob.addReplaceContext(getJob().getContext());
				} catch (Exception e) {
					// ignore
				}
			}
		}
	}

	public Job getReferencedTalendjob() {
		return referencedJob;
	}

	public String getReferencedJobName() {
		return referencedJobName;
	}

	public boolean isTransmitContext() throws Exception {
		return "true".equals(getComponentValueByName("TRANSMIT_WHOLE_CONTEXT"));
	}

}
