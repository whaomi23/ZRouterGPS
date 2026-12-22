(() => {
  const form = document.querySelector("[data-registration-wizard]");
  if (!form) return;

  const steps = Array.from(form.querySelectorAll("[data-registration-step]"));
  const progress = form.querySelector("[data-registration-progress]");
  const progressLabel = form.querySelector("[data-registration-progress-label]");
  const stepTitle = form.querySelector("[data-registration-step-title]");
  const progressBar = form.querySelector("[data-registration-progress-bar]");
  const progressBarContainer = form.querySelector("[data-registration-progressbar]");
  const previousButton = form.querySelector("[data-registration-previous]");
  const nextButton = form.querySelector("[data-registration-next]");
  const submitButton = form.querySelector('button[type="submit"]');

  if (!steps.length || !progress || !previousButton || !nextButton || !submitButton) return;

  let currentStep = Math.max(
    0,
    steps.findIndex((step) => step.querySelector('[role="alert"]'))
  );

  function renderStep(focusHeading) {
    steps.forEach((step, index) => {
      step.hidden = index !== currentStep;
    });

    const stepNumber = currentStep + 1;
    const totalSteps = steps.length;
    const legend = steps[currentStep].querySelector("legend");
    progress.hidden = false;
    progressLabel.textContent = `Fase ${stepNumber} de ${totalSteps}`;
    stepTitle.textContent = legend ? legend.textContent.trim() : "";
    progressBar.style.width = `${(stepNumber / totalSteps) * 100}%`;
    progressBarContainer.setAttribute("aria-valuenow", String(stepNumber));
    previousButton.hidden = currentStep === 0;
    nextButton.hidden = currentStep === totalSteps - 1;
    submitButton.hidden = currentStep !== totalSteps - 1;

    if (focusHeading && legend) legend.focus();
  }

  function validateCurrentStep() {
    const invalidControl = Array.from(
      steps[currentStep].querySelectorAll("input, select, textarea")
    ).find((control) => !control.disabled && !control.checkValidity());

    if (!invalidControl) return true;
    invalidControl.reportValidity();
    invalidControl.focus();
    return false;
  }

  nextButton.addEventListener("click", () => {
    if (!validateCurrentStep()) return;
    if (currentStep < steps.length - 1) {
      currentStep += 1;
      renderStep(true);
    }
  });

  previousButton.addEventListener("click", () => {
    if (currentStep > 0) {
      currentStep -= 1;
      renderStep(true);
    }
  });

  renderStep(false);
})();
