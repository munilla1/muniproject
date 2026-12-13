for (const [first, repeat] of [['password', 'password2'], ['passwordNueva', 'passwordNueva2']]) {
    const password = document.getElementById(first);
    const confirmation = document.getElementById(repeat);
    if (!password || !confirmation) continue;

    function validate() {
        confirmation.setCustomValidity(password.value === confirmation.value
            ? '' : 'Las contraseñas no coinciden.');
    }
    password.addEventListener('input', validate);
    confirmation.addEventListener('input', validate);
    confirmation.form.addEventListener('submit', event => {
        validate();
        if (!confirmation.reportValidity()) event.preventDefault();
    });
}
